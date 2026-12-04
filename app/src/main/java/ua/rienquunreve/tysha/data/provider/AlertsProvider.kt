package ua.rienquunreve.tysha.data.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import ua.rienquunreve.tysha.BuildConfig
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.AlertsSnapshot
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UaRegion
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

interface AlertsProvider {
    val id: String
    suspend fun fetchAll(): AlertsSnapshot
}

@Serializable
internal data class UbillingResponseDto(
    val source: String = "ubilling",
    val cachedat: String? = null,
    val states: Map<String, UbillingRegionStateDto>? = null
)

@Serializable
internal data class UbillingRegionStateDto(
    val alertnow: Boolean = false,
    val changed: String? = null
)

@Serializable
internal data class AiuAlertsEnvelopeDto(
    val alerts: List<AiuAlertDto> = emptyList()
)

@Serializable
internal data class AiuAlertDto(
    val id: Long? = null,
    @SerialName("location_title") val locationTitle: String? = null,
    @SerialName("location_type") val locationType: String? = null,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("finished_at") val finishedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("alert_type") val alertType: String? = null,
    @SerialName("location_uid") val locationUid: JsonPrimitive? = null,
    @SerialName("location_oblast") val locationOblast: String? = null,
    @SerialName("location_oblast_uid") val locationOblastUid: JsonPrimitive? = null,
    @SerialName("location_raion") val locationRaion: String? = null,
    val notes: String? = null
)

class UbillingAlertsProvider(
    private val client: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val minFetchIntervalMs: Long = MIN_FETCH_INTERVAL_MS,
    private val clockMs: () -> Long = System::currentTimeMillis
) : AlertsProvider {

    override val id: String = "ubilling"

    private val mutex = Mutex()
    private var lastSnapshot: AlertsSnapshot? = null
    private var lastFetchAtMs: Long = 0L

    override suspend fun fetchAll(): AlertsSnapshot = mutex.withLock {
        val now = clockMs()
        val cached = lastSnapshot
        if (cached != null && minFetchIntervalMs > 0L && (now - lastFetchAtMs) < minFetchIntervalMs) {
            return@withLock cached
        }

        val snapshot = fetchWithFallback(now)
        lastSnapshot = snapshot
        lastFetchAtMs = clockMs()
        snapshot
    }

    fun parseResponse(json: String, nowMs: Long = clockMs()): AlertsSnapshot =
        Companion.parseResponse(json, nowMs)

    private suspend fun fetchWithFallback(nowMs: Long): AlertsSnapshot {
        val primaryError: Throwable = try {
            return fetchSingleUrl(baseUrl, nowMs)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            t
        }

        val fallbackUrl = buildFallbackUrl(baseUrl)
        if (fallbackUrl == baseUrl) {
            throw primaryError
        }

        return try {
            fetchSingleUrl(fallbackUrl, clockMs())
        } catch (ce: CancellationException) {
            throw ce
        } catch (fallbackError: Throwable) {
            fallbackError.addSuppressed(primaryError)
            throw fallbackError
        }
    }

    private suspend fun fetchSingleUrl(url: String, nowMs: Long): AlertsSnapshot =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Ubilling HTTP ${response.code} for $url")
                }
                val body = response.body?.string()
                if (body.isNullOrBlank()) {
                    throw IOException("Empty Ubilling response for $url")
                }
                Companion.parseResponse(body, nowMs)
            }
        }

    companion object {
        const val DEFAULT_BASE_URL = "https://ubilling.net.ua/aerialalerts/"
        const val USER_AGENT = "Tysha/1.0 (+https://rienquunreve.com)"
        const val MIN_FETCH_INTERVAL_MS = 20_000L

        private val jsonParser = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun parseResponse(
            json: String,
            nowMs: Long = System.currentTimeMillis()
        ): AlertsSnapshot {
            val dto = jsonParser.decodeFromString(UbillingResponseDto.serializer(), json)
            val states = dto.states
                ?: throw IOException("Missing 'states' object in Ubilling response")

            val statusMap = LinkedHashMap<String, RegionAlertStatus>(UkraineRegions.all.size)
            for ((rawKey, regionState) in states) {
                val region = UkraineRegions.findByUbillingKey(rawKey) ?: continue
                val alertState = if (regionState.alertnow) AlertState.ACTIVE else AlertState.CLEAR
                val changedAtMs = parseKyivTimestampOrNull(regionState.changed)
                statusMap[region.id] = RegionAlertStatus(
                    regionId = region.id,
                    state = alertState,
                    threatType = ThreatType.AIR_RAID,
                    changedAtMs = changedAtMs
                )
            }

            // Ubilling omits AR Crimea while still reporting Sevastopol; mirror Sevastopol
            // onto Crimea so the map does not falsely show Crimea as clear during an alert.
            if (!statusMap.containsKey("crimea")) {
                statusMap["sevastopol"]?.let { sevastopolStatus ->
                    statusMap["crimea"] = sevastopolStatus.copy(regionId = "crimea")
                }
            }

            for (region in UkraineRegions.all) {
                if (!statusMap.containsKey(region.id)) {
                    statusMap[region.id] = RegionAlertStatus(
                        regionId = region.id,
                        state = AlertState.CLEAR,
                        threatType = ThreatType.AIR_RAID,
                        changedAtMs = null
                    )
                }
            }

            val sourceName = dto.source.trim().ifEmpty { "ubilling" }
            return AlertsSnapshot(
                fetchedAtMs = nowMs,
                sourceName = sourceName,
                statuses = statusMap
            )
        }

        internal fun buildFallbackUrl(baseUrl: String): String {
            val parsed = baseUrl.toHttpUrlOrNull()
            return if (parsed != null) {
                parsed.newBuilder()
                    .setQueryParameter("source", "aiu")
                    .build()
                    .toString()
            } else {
                val separator = if ('?' in baseUrl) "&" else "?"
                "$baseUrl${separator}source=aiu"
            }
        }
    }
}

class AlertsInUaProvider(
    private val client: OkHttpClient,
    private val tokenProvider: () -> String = { BuildConfig.ALERTS_IN_UA_TOKEN },
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val clockMs: () -> Long = System::currentTimeMillis
) : AlertsProvider {

    override val id: String = "alerts_in_ua"

    override suspend fun fetchAll(): AlertsSnapshot = withContext(Dispatchers.IO) {
        val token = tokenProvider().trim()
        if (token.isEmpty()) {
            throw IllegalStateException("alerts.in.ua API token is not configured")
        }

        val request = Request.Builder()
            .url(baseUrl)
            .header("User-Agent", UbillingAlertsProvider.USER_AGENT)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("alerts.in.ua HTTP ${response.code}")
            }
            val body = response.body?.string()
            if (body.isNullOrBlank()) {
                throw IOException("Empty alerts.in.ua response")
            }
            Companion.parseResponse(body, clockMs())
        }
    }

    fun parseResponse(json: String, nowMs: Long = clockMs()): AlertsSnapshot =
        Companion.parseResponse(json, nowMs)

    suspend fun fetchHistoryMonth(region: UaRegion): List<AlertHistoryEvent> =
        withContext(Dispatchers.IO) {
            val token = tokenProvider().trim()
            if (token.isEmpty()) {
                return@withContext emptyList()
            }

            val url = buildHistoryMonthUrl(baseUrl, region.aiuUid)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", UbillingAlertsProvider.USER_AGENT)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .get()
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext emptyList()
                    }
                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        return@withContext emptyList()
                    }
                    Companion.parseHistoryResponse(body, region.id)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        }

    fun parseHistoryResponse(json: String, regionId: String): List<AlertHistoryEvent> =
        Companion.parseHistoryResponse(json, regionId)

    private class RegionAccumulator {
        var hasFullAlert: Boolean = false
        var threatType: ThreatType = ThreatType.UNKNOWN
        var fullStartedAtMs: Long? = null
        var partialStartedAtMs: Long? = null
        val partialTitles: LinkedHashSet<String> = LinkedHashSet()
        var fullNotes: String = ""
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.alerts.in.ua/v1/alerts/active.json"

        private val jsonParser = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun parseResponse(
            json: String,
            nowMs: Long = System.currentTimeMillis()
        ): AlertsSnapshot {
            val trimmed = json.trim()
            val alerts: List<AiuAlertDto> = if (trimmed.startsWith("[")) {
                jsonParser.decodeFromString(ListSerializer(AiuAlertDto.serializer()), trimmed)
            } else {
                jsonParser.decodeFromString(AiuAlertsEnvelopeDto.serializer(), trimmed).alerts
            }

            val accumulators = LinkedHashMap<String, RegionAccumulator>()

            for (alert in alerts) {
                if (!alert.finishedAt.isNullOrBlank()) continue

                val uid = alert.locationUid?.content?.trim()?.toIntOrNull()
                val oblastUid = alert.locationOblastUid?.content?.trim()?.toIntOrNull()

                val region = resolveRegion(
                    uid = uid,
                    oblastUid = oblastUid,
                    locationOblast = alert.locationOblast,
                    locationTitle = alert.locationTitle
                ) ?: continue

                val isCitySpecial = region.id == "kyiv_city" || region.id == "sevastopol"
                val locType = alert.locationType?.trim()?.lowercase().orEmpty()
                val titleMatchesRegion = alert.locationTitle.isNullOrBlank() ||
                    UkraineRegions.findByOblastName(alert.locationTitle)?.id == region.id
                val isFullRegion = if (isCitySpecial) {
                    locType.isEmpty() || locType == "city" || locType == "oblast" || uid == region.aiuUid
                } else {
                    locType == "oblast" ||
                        (
                            locType.isEmpty() &&
                                alert.locationRaion.isNullOrBlank() &&
                                titleMatchesRegion &&
                                (uid == null || uid == region.aiuUid)
                            )
                }

                val threat = parseThreatType(alert.alertType)
                val startedAtMs = parseIsoOrKyivTimestampOrNull(alert.startedAt)

                val acc = accumulators.getOrPut(region.id) { RegionAccumulator() }
                if (threatSeverity(threat) > threatSeverity(acc.threatType)) {
                    acc.threatType = threat
                }

                if (isFullRegion) {
                    acc.hasFullAlert = true
                    if (startedAtMs != null) {
                        val existing = acc.fullStartedAtMs
                        acc.fullStartedAtMs = if (existing == null) startedAtMs else minOf(existing, startedAtMs)
                    }
                    val note = alert.notes?.trim().orEmpty()
                    if (note.isNotEmpty() && acc.fullNotes.isEmpty()) {
                        acc.fullNotes = note
                    }
                } else {
                    if (startedAtMs != null) {
                        val existing = acc.partialStartedAtMs
                        acc.partialStartedAtMs = if (existing == null) startedAtMs else minOf(existing, startedAtMs)
                    }
                    val title = alert.locationTitle?.trim().orEmpty()
                    if (title.isNotEmpty()) {
                        acc.partialTitles.add(title)
                    }
                }
            }

            val statusMap = LinkedHashMap<String, RegionAlertStatus>(UkraineRegions.all.size)
            for (region in UkraineRegions.all) {
                val acc = accumulators[region.id]
                if (acc == null) {
                    statusMap[region.id] = RegionAlertStatus(
                        regionId = region.id,
                        state = AlertState.CLEAR,
                        threatType = ThreatType.AIR_RAID,
                        changedAtMs = null
                    )
                } else {
                    val state = if (acc.hasFullAlert) AlertState.ACTIVE else AlertState.PARTIAL
                    val changedAtMs = if (acc.hasFullAlert) {
                        acc.fullStartedAtMs ?: acc.partialStartedAtMs
                    } else {
                        acc.partialStartedAtMs
                    }
                    val details = if (state == AlertState.PARTIAL) {
                        acc.partialTitles.take(3).joinToString(", ")
                    } else {
                        acc.fullNotes
                    }
                    val threat = if (acc.threatType == ThreatType.UNKNOWN && state != AlertState.CLEAR) {
                        ThreatType.AIR_RAID
                    } else {
                        acc.threatType
                    }
                    statusMap[region.id] = RegionAlertStatus(
                        regionId = region.id,
                        state = state,
                        threatType = threat,
                        changedAtMs = changedAtMs,
                        details = details
                    )
                }
            }

            return AlertsSnapshot(
                fetchedAtMs = nowMs,
                sourceName = "alerts.in.ua",
                statuses = statusMap
            )
        }

        fun parseHistoryResponse(json: String, regionId: String): List<AlertHistoryEvent> {
            val trimmed = json.trim()
            if (trimmed.isEmpty()) return emptyList()

            val alerts: List<AiuAlertDto> = try {
                if (trimmed.startsWith("[")) {
                    jsonParser.decodeFromString(ListSerializer(AiuAlertDto.serializer()), trimmed)
                } else {
                    jsonParser.decodeFromString(AiuAlertsEnvelopeDto.serializer(), trimmed).alerts
                }
            } catch (_: Throwable) {
                return emptyList()
            }

            val events = ArrayList<AlertHistoryEvent>(alerts.size)
            for (alert in alerts) {
                val startedAtMs = parseIsoOrKyivTimestampOrNull(alert.startedAt) ?: continue
                val rawEndedAtMs = parseIsoOrKyivTimestampOrNull(alert.finishedAt)
                val endedAtMs = rawEndedAtMs?.let { maxOf(startedAtMs, it) }
                val threat = if (alert.alertType.isNullOrBlank()) {
                    ThreatType.AIR_RAID
                } else {
                    parseThreatType(alert.alertType)
                }
                events += AlertHistoryEvent(
                    id = 0L,
                    regionId = regionId,
                    startedAtMs = startedAtMs,
                    endedAtMs = endedAtMs,
                    threatType = threat
                )
            }
            return events.sortedByDescending { it.startedAtMs }
        }

        internal fun buildHistoryMonthUrl(baseUrl: String, regionUid: Int): String {
            val path = "/v1/regions/$regionUid/alerts/month_ago.json"
            val parsed = baseUrl.toHttpUrlOrNull()
            return if (parsed != null) {
                parsed.newBuilder()
                    .encodedPath(path)
                    .query(null)
                    .build()
                    .toString()
            } else {
                "https://api.alerts.in.ua$path"
            }
        }

        private fun resolveRegion(
            uid: Int?,
            oblastUid: Int?,
            locationOblast: String?,
            locationTitle: String?
        ) = when {
            uid == 31 || oblastUid == 31 -> UkraineRegions.findById("kyiv_city")
            uid == 30 || oblastUid == 30 -> UkraineRegions.findById("sevastopol")
            else -> oblastUid?.let(UkraineRegions::findByAiuUid)
                ?: uid?.let(UkraineRegions::findByAiuUid)
                ?: locationOblast?.let(UkraineRegions::findByOblastName)
                ?: locationTitle?.let(UkraineRegions::findByOblastName)
        }

        internal fun parseThreatType(raw: String?): ThreatType = when (raw?.trim()?.lowercase()) {
            "air_raid" -> ThreatType.AIR_RAID
            "artillery_shelling" -> ThreatType.ARTILLERY
            "urban_fights" -> ThreatType.URBAN_FIGHTS
            "chemical" -> ThreatType.CHEMICAL
            "nuclear" -> ThreatType.NUCLEAR
            else -> ThreatType.UNKNOWN
        }

        private fun threatSeverity(type: ThreatType): Int = when (type) {
            ThreatType.UNKNOWN -> 0
            ThreatType.AIR_RAID -> 1
            ThreatType.ARTILLERY -> 2
            ThreatType.URBAN_FIGHTS -> 3
            ThreatType.CHEMICAL -> 4
            ThreatType.NUCLEAR -> 5
        }
    }
}

class DemoAlertsProvider(
    private val clockMs: () -> Long = System::currentTimeMillis
) : AlertsProvider {

    override val id: String = "demo"

    override suspend fun fetchAll(): AlertsSnapshot = buildDemoSnapshot(clockMs())

    fun buildDemoSnapshot(nowMs: Long = clockMs()): AlertsSnapshot {
        val activePresets = mapOf(
            "kharkiv" to (28L * 60_000L to ThreatType.AIR_RAID),
            "sumy" to (42L * 60_000L to ThreatType.AIR_RAID),
            "donetsk" to (95L * 60_000L to ThreatType.AIR_RAID),
            "luhansk" to (360L * 60_000L to ThreatType.AIR_RAID),
            "zaporizhzhia" to (19L * 60_000L to ThreatType.AIR_RAID)
        )
        val partialPresets = mapOf(
            "dnipro" to Triple(34L * 60_000L, ThreatType.ARTILLERY, "Нікопольський район"),
            "mykolaiv" to Triple(51L * 60_000L, ThreatType.AIR_RAID, "Очаківська громада")
        )

        val statuses = LinkedHashMap<String, RegionAlertStatus>(UkraineRegions.all.size)
        for ((index, region) in UkraineRegions.all.withIndex()) {
            val active = activePresets[region.id]
            val partial = partialPresets[region.id]
            statuses[region.id] = when {
                active != null -> RegionAlertStatus(
                    regionId = region.id,
                    state = AlertState.ACTIVE,
                    threatType = active.second,
                    changedAtMs = nowMs - active.first
                )
                partial != null -> RegionAlertStatus(
                    regionId = region.id,
                    state = AlertState.PARTIAL,
                    threatType = partial.second,
                    changedAtMs = nowMs - partial.first,
                    details = partial.third
                )
                else -> RegionAlertStatus(
                    regionId = region.id,
                    state = AlertState.CLEAR,
                    threatType = ThreatType.AIR_RAID,
                    changedAtMs = nowMs - ((125L + (index % 5) * 35L) * 60_000L)
                )
            }
        }

        return AlertsSnapshot(
            fetchedAtMs = nowMs,
            sourceName = "Demo (offline)",
            statuses = statuses
        )
    }

    fun generateDemoHistory(
        regionId: String = UkraineRegions.DEFAULT_REGION_ID,
        days: Int = 14,
        nowMs: Long = clockMs(),
        zone: ZoneId = AlertStatsCalculator.KYIV_ZONE
    ): List<AlertHistoryEvent> = Companion.generateDemoHistory(
        regionId = regionId,
        days = days,
        nowMs = nowMs,
        zone = zone
    )

    companion object {
        fun generateDemoHistory(
            regionId: String = UkraineRegions.DEFAULT_REGION_ID,
            days: Int = 14,
            nowMs: Long = System.currentTimeMillis(),
            zone: ZoneId = AlertStatsCalculator.KYIV_ZONE
        ): List<AlertHistoryEvent> {
            val safeDays = days.coerceAtLeast(1)
            val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            val regionSeed = abs(regionId.hashCode())
            val events = ArrayList<AlertHistoryEvent>()
            var nextId = 1L

            for (daysAgo in (safeDays - 1) downTo 0) {
                val date = today.minusDays(daysAgo.toLong())
                val selector = (regionSeed + daysAgo * 7) % 10

                // Realistic calm days mixed with night and occasional daytime alerts
                if (selector in listOf(0, 2, 4, 6, 8, 9)) {
                    val nightStartHour = when (selector) {
                        0 -> 1
                        2 -> 2
                        4 -> 23
                        6 -> 3
                        8 -> 0
                        else -> 4
                    }
                    val nightStartMinute = (selector * 11 + daysAgo * 5) % 45
                    val durationMinutes = when (selector) {
                        0 -> 48L
                        2 -> 72L
                        4 -> 85L
                        6 -> 36L
                        8 -> 64L
                        else -> 29L
                    }
                    val startDate = if (nightStartHour == 23) date.minusDays(1) else date
                    val startMs = ZonedDateTime.of(
                        startDate,
                        LocalTime.of(nightStartHour, nightStartMinute),
                        zone
                    ).toInstant().toEpochMilli()
                    val endMs = startMs + durationMinutes * 60_000L
                    if (endMs <= nowMs - 5 * 60_000L) {
                        events += AlertHistoryEvent(
                            id = nextId++,
                            regionId = regionId,
                            startedAtMs = startMs,
                            endedAtMs = endMs,
                            threatType = ThreatType.AIR_RAID
                        )
                    }
                }

                if (selector in listOf(1, 2, 5, 8)) {
                    val dayStartHour = 10 + (selector * 2) % 9
                    val dayStartMinute = (daysAgo * 13 + selector * 7) % 50
                    val durationMinutes = 25L + (selector * 9L)
                    val startMs = ZonedDateTime.of(
                        date,
                        LocalTime.of(dayStartHour, dayStartMinute),
                        zone
                    ).toInstant().toEpochMilli()
                    val endMs = startMs + durationMinutes * 60_000L
                    if (endMs <= nowMs - 5 * 60_000L) {
                        events += AlertHistoryEvent(
                            id = nextId++,
                            regionId = regionId,
                            startedAtMs = startMs,
                            endedAtMs = endMs,
                            threatType = ThreatType.AIR_RAID
                        )
                    }
                }
            }

            return events.sortedByDescending { it.startedAtMs }
        }
    }
}

private const val SENTINEL_EPOCH_CUTOFF_MS = 86_400_000L
private val KYIV_DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

internal fun parseKyivTimestampOrNull(raw: String?): Long? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.startsWith("1970-01-01")) {
        return null
    }
    val parsedMs = runCatching {
        LocalDateTime.parse(trimmed, KYIV_DATE_TIME_FORMATTER)
            .atZone(AlertStatsCalculator.KYIV_ZONE)
            .toInstant()
            .toEpochMilli()
    }.getOrNull() ?: parseIsoTimestampOrNull(trimmed)

    return parsedMs?.takeIf { it >= SENTINEL_EPOCH_CUTOFF_MS }
}

internal fun parseIsoOrKyivTimestampOrNull(raw: String?): Long? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.startsWith("1970-01-01")) {
        return null
    }
    val parsedMs = parseIsoTimestampOrNull(trimmed)
        ?: runCatching {
            LocalDateTime.parse(trimmed, KYIV_DATE_TIME_FORMATTER)
                .atZone(AlertStatsCalculator.KYIV_ZONE)
                .toInstant()
                .toEpochMilli()
        }.getOrNull()

    return parsedMs?.takeIf { it >= SENTINEL_EPOCH_CUTOFF_MS }
}

private fun parseIsoTimestampOrNull(value: String): Long? =
    runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
