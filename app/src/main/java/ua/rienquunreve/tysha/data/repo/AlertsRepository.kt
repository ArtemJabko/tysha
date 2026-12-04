package ua.rienquunreve.tysha.data.repo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.rienquunreve.tysha.BuildConfig
import ua.rienquunreve.tysha.data.db.AlertHistoryEntity
import ua.rienquunreve.tysha.data.db.AlertsDao
import ua.rienquunreve.tysha.data.db.CachedStatusEntity
import ua.rienquunreve.tysha.data.prefs.AppSettings
import ua.rienquunreve.tysha.data.prefs.SettingsRepository
import ua.rienquunreve.tysha.data.provider.AlertsInUaProvider
import ua.rienquunreve.tysha.data.provider.AlertsProvider
import ua.rienquunreve.tysha.data.provider.DemoAlertsProvider
import ua.rienquunreve.tysha.data.provider.KpszsuFeedProvider
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.AlertsSnapshot
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.SleepAlertStats
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import ua.rienquunreve.tysha.domain.threats.*
import java.time.Instant
import kotlin.math.abs

data class RegionAlertTransition(
    val regionId: String,
    val previousState: AlertState,
    val newState: AlertState,
    val threatType: ThreatType,
    val changedAtMs: Long,
    val details: String = "",
    val isPrimary: Boolean = false
) {
    val isAlertStarted: Boolean
        get() = previousState == AlertState.CLEAR && newState != AlertState.CLEAR

    val isAlertEnded: Boolean
        get() = previousState != AlertState.CLEAR && newState == AlertState.CLEAR

    val isEscalated: Boolean
        get() = previousState == AlertState.PARTIAL && newState == AlertState.ACTIVE
}

data class RefreshResult(
    val snapshot: AlertsSnapshot,
    val transitions: List<RegionAlertTransition>,
    val fromCache: Boolean = false,
    val errorMessage: String? = null
)

class AlertsRepository(
    private val dao: AlertsDao,
    private val settingsRepository: SettingsRepository,
    private val ubillingProvider: AlertsProvider,
    private val alertsInUaProvider: AlertsProvider,
    private val kpszsuProvider: KpszsuFeedProvider,
    private val demoProvider: DemoAlertsProvider = DemoAlertsProvider(),
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val refreshMutex = Mutex()
    private val _threatsFlow = MutableStateFlow<KpszsuFeedResult?>(null)
    val threatsFlow: StateFlow<KpszsuFeedResult?> = _threatsFlow.asStateFlow()

    val allHistoryFlow: Flow<List<AlertHistoryEvent>>
        get() = observeAllHistory()

    fun observeCachedSnapshot(): Flow<AlertsSnapshot?> =
        combine(dao.observeCachedStatuses(), settingsRepository.settings) { cached, settings ->
            if (settings.demoMode) {
                demoProvider.buildDemoSnapshot(clockMs())
            } else {
                cached.toSnapshotOrNull()
            }
        }

    suspend fun getCachedSnapshot(): AlertsSnapshot? {
        val settings = settingsRepository.current()
        return if (settings.demoMode) {
            demoProvider.buildDemoSnapshot(clockMs())
        } else {
            dao.getCachedStatuses().toSnapshotOrNull()
        }
    }

    suspend fun refresh(fallbackToCache: Boolean = true): RefreshResult = refreshMutex.withLock {
        val settings = settingsRepository.current()
        if (settings.demoMode) {
            return@withLock RefreshResult(
                snapshot = demoProvider.fetchAll(),
                transitions = emptyList(),
                fromCache = false
            )
        }

        val liveSnapshot = try {
            fetchFromConfiguredProvider(settings)
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Throwable) {
            if (fallbackToCache) {
                val cached = dao.getCachedStatuses().toSnapshotOrNull()
                if (cached != null) {
                    return@withLock RefreshResult(
                        snapshot = cached,
                        transitions = emptyList(),
                        fromCache = true,
                        errorMessage = error.message ?: "Network error"
                    )
                }
            }
            throw error
        }

        val previousEntities = dao.getCachedStatuses()
        val transitions = diffAndRecordHistory(
            previousEntities = previousEntities,
            snapshot = liveSnapshot,
            settings = settings
        )

        val entitiesToStore = liveSnapshot.statuses.values.map { status ->
            CachedStatusEntity.fromDomain(
                status = status,
                fetchedAtMs = liveSnapshot.fetchedAtMs,
                sourceName = liveSnapshot.sourceName
            )
        }
        dao.upsertCachedStatuses(entitiesToStore)

        RefreshResult(
            snapshot = liveSnapshot,
            transitions = transitions,
            fromCache = false
        )
    }

    suspend fun syncWatchedRegions(): List<RegionAlertTransition> =
        refresh(fallbackToCache = false).transitions

    suspend fun loadHistoryStats(regionId: String, days: Int = 7): SleepAlertStats {
        val safeDays = days.coerceAtLeast(1)
        val settings = settingsRepository.current()
        val nowMs = clockMs()
        val events = if (settings.demoMode) {
            demoProvider.generateDemoHistory(
                regionId = regionId,
                days = safeDays,
                nowMs = nowMs
            )
        } else {
            val sinceMs = computeWindowStartMs(safeDays, nowMs)
            dao.getHistoryForRegionSince(regionId, sinceMs).map { it.toDomain() }
        }
        return AlertStatsCalculator.computeStats(
            events = events,
            days = safeDays,
            nowMs = nowMs,
            nightStartHour = settings.nightStartHour,
            nightEndHour = settings.nightEndHour
        )
    }

    fun observeHistoryStats(regionId: String, days: Int = 7): Flow<SleepAlertStats> {
        val safeDays = days.coerceAtLeast(1)
        val sinceMs = computeWindowStartMs(safeDays, clockMs())
        return combine(
            dao.observeHistoryForRegionSince(regionId, sinceMs),
            settingsRepository.settings
        ) { entities, settings ->
            val nowMs = clockMs()
            val events = if (settings.demoMode) {
                demoProvider.generateDemoHistory(
                    regionId = regionId,
                    days = safeDays,
                    nowMs = nowMs
                )
            } else {
                entities.map { it.toDomain() }
            }
            AlertStatsCalculator.computeStats(
                events = events,
                days = safeDays,
                nowMs = nowMs,
                nightStartHour = settings.nightStartHour,
                nightEndHour = settings.nightEndHour
            )
        }
    }

    suspend fun loadRecentHistory(regionId: String, limit: Int = 50): List<AlertHistoryEvent> {
        val settings = settingsRepository.current()
        return if (settings.demoMode) {
            demoProvider.generateDemoHistory(
                regionId = regionId,
                days = 14,
                nowMs = clockMs()
            ).take(limit)
        } else {
            dao.getRecentHistoryForRegion(regionId, limit).map { it.toDomain() }
        }
    }

    fun observeAllHistory(limit: Int = 200): Flow<List<AlertHistoryEvent>> =
        combine(dao.observeAllHistory(limit), settingsRepository.settings) { entities, settings ->
            if (settings.demoMode) {
                val nowMs = clockMs()
                settings.watchedRegionIds
                    .flatMap { regionId ->
                        demoProvider.generateDemoHistory(
                            regionId = regionId,
                            days = 14,
                            nowMs = nowMs
                        )
                    }
                    .sortedByDescending { it.startedAtMs }
                    .take(limit)
            } else {
                entities.map { it.toDomain() }
            }
        }

    suspend fun refreshThreats(demoMode: Boolean): KpszsuFeedResult? {
        val now = clockMs()
        return try {
            val result = if (demoMode) {
                kpszsuProvider.demoResult(now)
            } else {
                kpszsuProvider.fetch(now)
            }
            _threatsFlow.value = result
            result
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun syncRemoteHistoryIfAvailable(regionId: String) {
        if (BuildConfig.ALERTS_IN_UA_TOKEN.isBlank()) return
        if (settingsRepository.current().demoMode) return
        val region = UkraineRegions.findById(regionId) ?: return
        val provider = alertsInUaProvider as? AlertsInUaProvider ?: return

        val remoteEvents = provider.fetchHistoryMonth(region)
        if (remoteEvents.isEmpty()) return

        val existingStarts = dao.getHistoryForRegion(regionId)
            .mapTo(ArrayList()) { it.startedAtMs }
        val toInsert = ArrayList<AlertHistoryEntity>()
        for (event in remoteEvents) {
            val isDuplicate = existingStarts.any { abs(it - event.startedAtMs) <= 60_000L }
            if (!isDuplicate) {
                existingStarts.add(event.startedAtMs)
                toInsert.add(
                    AlertHistoryEntity(
                        id = 0L,
                        regionId = regionId,
                        startedAtMs = event.startedAtMs,
                        endedAtMs = event.endedAtMs,
                        threatType = event.threatType.name
                    )
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertHistoryEvents(toInsert)
        }
    }

    suspend fun clearHistory() {
        dao.clearHistory()
    }

    private suspend fun fetchFromConfiguredProvider(settings: AppSettings): AlertsSnapshot {
        if (settings.alertsInUaToken.isNotBlank()) {
            try {
                return alertsInUaProvider.fetchAll()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Fall back to open zero-auth Ubilling API if personal token fails
            }
        }
        return ubillingProvider.fetchAll()
    }

    private suspend fun diffAndRecordHistory(
        previousEntities: List<CachedStatusEntity>,
        snapshot: AlertsSnapshot,
        settings: AppSettings
    ): List<RegionAlertTransition> {
        val previousByRegion = previousEntities.associateBy { it.regionId }
        val isInitialSync = previousByRegion.isEmpty()
        val transitions = mutableListOf<RegionAlertTransition>()

        for (regionId in settings.watchedRegionIds) {
            val newStatus = snapshot.statusFor(regionId)
            val newState = newStatus.state
            val prevState = previousByRegion[regionId]?.state?.let(::parseAlertState)
                ?: AlertState.CLEAR
            val eventTimeMs = resolveEventTimeMs(newStatus.changedAtMs, snapshot.fetchedAtMs)

            if (isInitialSync) {
                if (newState != AlertState.CLEAR && dao.getOpenHistoryEvent(regionId) == null) {
                    dao.insertHistoryEvent(
                        AlertHistoryEntity(
                            regionId = regionId,
                            startedAtMs = eventTimeMs,
                            endedAtMs = null,
                            threatType = newStatus.threatType.name
                        )
                    )
                }
                continue
            }

            when {
                prevState == AlertState.CLEAR && newState != AlertState.CLEAR -> {
                    if (dao.getOpenHistoryEvent(regionId) == null) {
                        dao.insertHistoryEvent(
                            AlertHistoryEntity(
                                regionId = regionId,
                                startedAtMs = eventTimeMs,
                                endedAtMs = null,
                                threatType = newStatus.threatType.name
                            )
                        )
                    }
                    transitions += RegionAlertTransition(
                        regionId = regionId,
                        previousState = prevState,
                        newState = newState,
                        threatType = newStatus.threatType,
                        changedAtMs = eventTimeMs,
                        details = newStatus.details,
                        isPrimary = regionId == settings.primaryRegionId
                    )
                }

                prevState != AlertState.CLEAR && newState == AlertState.CLEAR -> {
                    val openEvent = dao.getOpenHistoryEvent(regionId)
                    val closeTimeMs = if (openEvent != null) {
                        maxOf(openEvent.startedAtMs, eventTimeMs)
                    } else {
                        eventTimeMs
                    }
                    if (openEvent != null) {
                        dao.closeOpenHistoryEvents(regionId, closeTimeMs)
                    }
                    transitions += RegionAlertTransition(
                        regionId = regionId,
                        previousState = prevState,
                        newState = newState,
                        threatType = newStatus.threatType,
                        changedAtMs = closeTimeMs,
                        details = newStatus.details,
                        isPrimary = regionId == settings.primaryRegionId
                    )
                }

                prevState != newState -> {
                    if (dao.getOpenHistoryEvent(regionId) == null) {
                        dao.insertHistoryEvent(
                            AlertHistoryEntity(
                                regionId = regionId,
                                startedAtMs = eventTimeMs,
                                endedAtMs = null,
                                threatType = newStatus.threatType.name
                            )
                        )
                    }
                    transitions += RegionAlertTransition(
                        regionId = regionId,
                        previousState = prevState,
                        newState = newState,
                        threatType = newStatus.threatType,
                        changedAtMs = eventTimeMs,
                        details = newStatus.details,
                        isPrimary = regionId == settings.primaryRegionId
                    )
                }

                newState != AlertState.CLEAR -> {
                    if (dao.getOpenHistoryEvent(regionId) == null) {
                        dao.insertHistoryEvent(
                            AlertHistoryEntity(
                                regionId = regionId,
                                startedAtMs = eventTimeMs,
                                endedAtMs = null,
                                threatType = newStatus.threatType.name
                            )
                        )
                    }
                }

                else -> {
                    val staleOpen = dao.getOpenHistoryEvent(regionId)
                    if (staleOpen != null) {
                        dao.closeOpenHistoryEvents(
                            regionId = regionId,
                            endedAtMs = maxOf(staleOpen.startedAtMs, eventTimeMs)
                        )
                    }
                }
            }
        }

        // Clean up any open interval for regions that were unwatched while alerted and are now clear
        for ((regionId, prevEntity) in previousByRegion) {
            if (regionId in settings.watchedRegionIds) continue
            val newStatus = snapshot.statusFor(regionId)
            if (prevEntity.state != AlertState.CLEAR.name && newStatus.state == AlertState.CLEAR) {
                val openEvent = dao.getOpenHistoryEvent(regionId)
                if (openEvent != null) {
                    val closeTimeMs = maxOf(
                        openEvent.startedAtMs,
                        resolveEventTimeMs(newStatus.changedAtMs, snapshot.fetchedAtMs)
                    )
                    dao.closeOpenHistoryEvents(regionId, closeTimeMs)
                }
            }
        }

        return transitions.sortedByDescending { it.isPrimary }
    }

    private fun computeWindowStartMs(days: Int, nowMs: Long): Long {
        val zone = AlertStatsCalculator.KYIV_ZONE
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return today.minusDays((days - 1).toLong())
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
    }

    private fun resolveEventTimeMs(changedAtMs: Long?, fetchedAtMs: Long): Long {
        return if (changedAtMs != null && changedAtMs > 0L && changedAtMs <= fetchedAtMs) {
            changedAtMs
        } else {
            fetchedAtMs
        }
    }

    private fun parseAlertState(raw: String): AlertState =
        AlertState.entries.firstOrNull { it.name == raw } ?: AlertState.CLEAR

    private fun List<CachedStatusEntity>.toSnapshotOrNull(): AlertsSnapshot? {
        if (isEmpty()) return null
        val fetchedAtMs = maxOf { it.fetchedAtMs }
        val sourceName = first().sourceName
        val byId = LinkedHashMap<String, RegionAlertStatus>(UkraineRegions.all.size)
        for (entity in this) {
            byId[entity.regionId] = entity.toDomain()
        }
        for (region in UkraineRegions.all) {
            if (!byId.containsKey(region.id)) {
                byId[region.id] = RegionAlertStatus(
                    regionId = region.id,
                    state = AlertState.CLEAR
                )
            }
        }
        return AlertsSnapshot(
            fetchedAtMs = fetchedAtMs,
            sourceName = sourceName,
            statuses = byId
        )
    }
}
