package ua.rienquunreve.tysha.domain

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Test
import ua.rienquunreve.tysha.data.provider.AlertsInUaProvider
import ua.rienquunreve.tysha.data.provider.UbillingAlertsProvider
import ua.rienquunreve.tysha.domain.map.UkraineMapLoader
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.ThreatType
import ua.rienquunreve.tysha.domain.model.UkraineRegions
import ua.rienquunreve.tysha.domain.stats.AlertStatsCalculator
import java.time.Instant
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

private fun readFixture(name: String): String {
    val path = "fixtures/$name"
    val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream(path)
        ?: UbillingAlertsProviderTest::class.java.classLoader?.getResourceAsStream(path)
        ?: error("Missing test fixture resource: $path")
    return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
}

private fun kyivEpochMs(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int = 0,
    second: Int = 0
): Long = ZonedDateTime.of(
    year,
    month,
    day,
    hour,
    minute,
    second,
    0,
    AlertStatsCalculator.KYIV_ZONE
).toInstant().toEpochMilli()

class UbillingAlertsProviderTest {

    @Test
    fun parsesRealUbillingDefaultFixture_mapsAll26EntriesCleanly() {
        val rawJson = readFixture("ubilling_default.json")
        val rawStates = Json.parseToJsonElement(rawJson).jsonObject.getValue("states").jsonObject
        assertThat(rawStates.keys).hasSize(26)

        val mappedIds = rawStates.keys.map { rawKey ->
            val region = UkraineRegions.findByUbillingKey(rawKey)
            assertThat(region).isNotNull()
            requireNotNull(region).id
        }
        assertThat(mappedIds.toSet()).hasSize(26)

        val fixedNowMs = kyivEpochMs(2026, 12, 4, 14, 0, 0)
        val snapshot = UbillingAlertsProvider.parseResponse(rawJson, nowMs = fixedNowMs)

        assertThat(snapshot.fetchedAtMs).isEqualTo(fixedNowMs)
        assertThat(snapshot.sourceName).isEqualTo("Vadym Klymenko API (default)")
        assertThat(snapshot.statuses).hasSize(UkraineRegions.all.size)
        // 13 alerted entries in Ubilling states + Crimea mirrored from Sevastopol
        assertThat(snapshot.activeCount).isEqualTo(14)
        assertThat(snapshot.partialCount).isEqualTo(0)
        assertThat(snapshot.alertedCount).isEqualTo(14)

        for (regionId in mappedIds) {
            assertThat(snapshot.statusFor(regionId).changedAtMs).isNotNull()
        }

        val kyivCity = snapshot.statusFor("kyiv_city")
        assertThat(kyivCity.state).isEqualTo(AlertState.CLEAR)
        assertThat(kyivCity.changedAtMs).isEqualTo(kyivEpochMs(2026, 12, 4, 13, 52, 14))

        val kyivOblast = snapshot.statusFor("kyiv_oblast")
        assertThat(kyivOblast.state).isEqualTo(AlertState.ACTIVE)
        assertThat(kyivOblast.changedAtMs).isEqualTo(kyivEpochMs(2026, 12, 4, 13, 38, 32))

        val sevastopol = snapshot.statusFor("sevastopol")
        assertThat(sevastopol.state).isEqualTo(AlertState.ACTIVE)
        assertThat(sevastopol.changedAtMs).isEqualTo(kyivEpochMs(2022, 12, 11, 0, 22, 0))

        assertThat(snapshot.statusFor("lviv").state).isEqualTo(AlertState.CLEAR)
        assertThat(snapshot.statusFor("kharkiv").state).isEqualTo(AlertState.ACTIVE)

        val crimea = snapshot.statusFor("crimea")
        assertThat(crimea.state).isEqualTo(AlertState.ACTIVE)
        assertThat(crimea.changedAtMs).isEqualTo(kyivEpochMs(2022, 12, 11, 0, 22, 0))
    }

    @Test
    fun parsesUbillingResponse_preservesExplicitCrimeaWhenPresent() {
        val payload = """
            {
              "source": "ubilling",
              "states": {
                "Севастополь": {"alertnow": true, "changed": "2026-12-04 10:00:00"},
                "Автономна Республіка Крим": {"alertnow": false, "changed": "2026-12-04 12:30:00"}
              }
            }
        """.trimIndent()

        val snapshot = UbillingAlertsProvider.parseResponse(payload)
        assertThat(snapshot.statusFor("sevastopol").state).isEqualTo(AlertState.ACTIVE)
        val crimea = snapshot.statusFor("crimea")
        assertThat(crimea.state).isEqualTo(AlertState.CLEAR)
        assertThat(crimea.changedAtMs).isEqualTo(kyivEpochMs(2026, 12, 4, 12, 30, 0))
    }

    @Test
    fun parsesRealUbillingAiuFixture_handles1970SentinelSafely() {
        val rawJson = readFixture("ubilling_aiu.json")
        val rawStates = Json.parseToJsonElement(rawJson).jsonObject.getValue("states").jsonObject
        assertThat(rawStates.keys).hasSize(25)

        val sentinelRegionIds = rawStates.entries
            .filter { (_, value) ->
                value.jsonObject["changed"]?.jsonPrimitive?.content.orEmpty()
                    .startsWith("1970-01-01")
            }
            .map { (key, _) -> requireNotNull(UkraineRegions.findByUbillingKey(key)).id }
        assertThat(sentinelRegionIds).hasSize(12)

        val fixedNowMs = kyivEpochMs(2026, 12, 4, 14, 0, 0)
        val snapshot = UbillingAlertsProvider.parseResponse(rawJson, nowMs = fixedNowMs)

        assertThat(snapshot.sourceName).isEqualTo("alerts.in.ua API")
        assertThat(snapshot.statuses).hasSize(UkraineRegions.all.size)
        assertThat(snapshot.activeCount).isEqualTo(13)

        for (regionId in sentinelRegionIds) {
            val status = snapshot.statusFor(regionId)
            assertThat(status.state).isEqualTo(AlertState.CLEAR)
            assertThat(status.changedAtMs).isNull()
        }

        val minValidTimestampMs = kyivEpochMs(2022, 1, 1, 0, 0, 0)
        for (status in snapshot.statuses.values) {
            val changedAt = status.changedAtMs
            if (changedAt != null) {
                assertThat(changedAt).isAtLeast(minValidTimestampMs)
            }
        }

        val kirovohrad = snapshot.statusFor("kirovohrad")
        assertThat(kirovohrad.state).isEqualTo(AlertState.ACTIVE)
        assertThat(kirovohrad.changedAtMs).isEqualTo(kyivEpochMs(2026, 12, 4, 13, 51, 40))

        assertThat(snapshot.statusFor("kyiv_city").changedAtMs).isNull()
        assertThat(snapshot.statusFor("lviv").changedAtMs).isNull()
    }

    @Test
    fun alertsInUaProvider_parsesAirRaidArtilleryAndPartialAlerts() {
        val payload = """
            {
              "alerts": [
                {
                  "id": 1001,
                  "location_title": "Харківська область",
                  "location_type": "oblast",
                  "started_at": "2026-12-04T11:30:00+00:00",
                  "finished_at": null,
                  "alert_type": "air_raid",
                  "location_uid": "22",
                  "location_oblast": "Харківська область",
                  "location_oblast_uid": 22,
                  "notes": "Ракетна небезпека"
                },
                {
                  "id": 1002,
                  "location_title": "м. Київ",
                  "location_type": "city",
                  "started_at": "2026-12-04T11:40:00Z",
                  "finished_at": null,
                  "alert_type": "air_raid",
                  "location_uid": 31,
                  "location_oblast": "м. Київ",
                  "location_oblast_uid": 31
                },
                {
                  "id": 1003,
                  "location_title": "Нікопольський район",
                  "location_type": "raion",
                  "started_at": "2026-12-04T10:15:00Z",
                  "finished_at": null,
                  "alert_type": "artillery_shelling",
                  "location_uid": "1099",
                  "location_oblast": "Дніпропетровська область",
                  "location_oblast_uid": 9,
                  "location_raion": "Нікопольський район"
                },
                {
                  "id": 1004,
                  "location_title": "Марганецька громада",
                  "location_type": "hromada",
                  "started_at": "2026-12-04T10:45:00Z",
                  "finished_at": null,
                  "alert_type": "air_raid",
                  "location_uid": "1105",
                  "location_oblast": "Дніпропетровська область",
                  "location_oblast_uid": 9
                },
                {
                  "id": 1005,
                  "location_title": "Львівська область",
                  "location_type": "oblast",
                  "started_at": "2026-12-04T08:00:00Z",
                  "finished_at": "2026-12-04T09:00:00Z",
                  "alert_type": "air_raid",
                  "location_uid": 27,
                  "location_oblast_uid": 27
                }
              ]
            }
        """.trimIndent()

        val fixedNowMs = Instant.parse("2026-12-04T12:00:00Z").toEpochMilli()
        val snapshot = AlertsInUaProvider.parseResponse(payload, nowMs = fixedNowMs)

        assertThat(snapshot.fetchedAtMs).isEqualTo(fixedNowMs)
        assertThat(snapshot.sourceName).isEqualTo("alerts.in.ua")
        assertThat(snapshot.statuses).hasSize(UkraineRegions.all.size)
        assertThat(snapshot.activeCount).isEqualTo(2)
        assertThat(snapshot.partialCount).isEqualTo(1)
        assertThat(snapshot.alertedCount).isEqualTo(3)

        val kharkiv = snapshot.statusFor("kharkiv")
        assertThat(kharkiv.state).isEqualTo(AlertState.ACTIVE)
        assertThat(kharkiv.threatType).isEqualTo(ThreatType.AIR_RAID)
        assertThat(kharkiv.changedAtMs).isEqualTo(Instant.parse("2026-12-04T11:30:00Z").toEpochMilli())
        assertThat(kharkiv.details).isEqualTo("Ракетна небезпека")

        val kyiv = snapshot.statusFor("kyiv_city")
        assertThat(kyiv.state).isEqualTo(AlertState.ACTIVE)
        assertThat(kyiv.threatType).isEqualTo(ThreatType.AIR_RAID)
        assertThat(kyiv.changedAtMs).isEqualTo(Instant.parse("2026-12-04T11:40:00Z").toEpochMilli())

        val dnipro = snapshot.statusFor("dnipro")
        assertThat(dnipro.state).isEqualTo(AlertState.PARTIAL)
        assertThat(dnipro.threatType).isEqualTo(ThreatType.ARTILLERY)
        assertThat(dnipro.changedAtMs).isEqualTo(Instant.parse("2026-12-04T10:15:00Z").toEpochMilli())
        assertThat(dnipro.details).isEqualTo("Нікопольський район, Марганецька громада")

        val lviv = snapshot.statusFor("lviv")
        assertThat(lviv.state).isEqualTo(AlertState.CLEAR)
        assertThat(lviv.changedAtMs).isNull()
    }

    @Test
    fun alertsInUaProvider_parsesRawArrayAndEscalatesPartialToFull() {
        val rawArrayPayload = """
            [
              {
                "id": 2001,
                "location_title": "Шосткинський район",
                "location_type": "raion",
                "started_at": "2026-12-04T09:00:00Z",
                "alert_type": "artillery_shelling",
                "location_oblast_uid": 20
              },
              {
                "id": 2002,
                "location_title": "Сумська область",
                "location_type": "oblast",
                "started_at": "2026-12-04T09:20:00Z",
                "alert_type": "air_raid",
                "location_uid": 20,
                "location_oblast_uid": 20
              },
              {
                "id": 2003,
                "location_title": "Покровський район",
                "location_type": "raion",
                "started_at": "2026-12-04T08:30:00Z",
                "alert_type": "urban_fights",
                "location_oblast_uid": 28
              }
            ]
        """.trimIndent()

        val snapshot = AlertsInUaProvider.parseResponse(rawArrayPayload, nowMs = 1_796_385_600_000L)

        val sumy = snapshot.statusFor("sumy")
        assertThat(sumy.state).isEqualTo(AlertState.ACTIVE)
        assertThat(sumy.threatType).isEqualTo(ThreatType.ARTILLERY)
        assertThat(sumy.changedAtMs).isEqualTo(Instant.parse("2026-12-04T09:20:00Z").toEpochMilli())

        val donetsk = snapshot.statusFor("donetsk")
        assertThat(donetsk.state).isEqualTo(AlertState.PARTIAL)
        assertThat(donetsk.threatType).isEqualTo(ThreatType.URBAN_FIGHTS)
        assertThat(donetsk.details).isEqualTo("Покровський район")
    }

    @Test
    fun ubillingProvider_sendsPoliteHeadersViaMockWebServer() = runTest {
        val server = MockWebServer()
        val client = OkHttpClient()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "application/json; charset=utf-8")
                    .setBody(readFixture("ubilling_default.json"))
            )
            server.start()

            val fixedNowMs = kyivEpochMs(2026, 12, 4, 14, 5, 0)
            val provider = UbillingAlertsProvider(
                client = client,
                baseUrl = server.url("/aerialalerts/").toString(),
                minFetchIntervalMs = 0L,
                clockMs = { fixedNowMs }
            )

            val snapshot = provider.fetchAll()
            val recorded = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))

            assertThat(recorded.method).isEqualTo("GET")
            assertThat(recorded.path).isEqualTo("/aerialalerts/")
            assertThat(recorded.getHeader("User-Agent")).isEqualTo(UbillingAlertsProvider.USER_AGENT)
            assertThat(recorded.getHeader("Accept")).isEqualTo("application/json")
            assertThat(snapshot.activeCount).isEqualTo(14)
            assertThat(snapshot.statuses).hasSize(UkraineRegions.all.size)
        } finally {
            server.shutdown()
            client.connectionPool.evictAll()
        }
    }

    @Test
    fun ubillingProvider_fallsBackToAiuAndRespectsMinFetchInterval() = runTest {
        val server = MockWebServer()
        val client = OkHttpClient()
        try {
            server.enqueue(MockResponse().setResponseCode(503))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(readFixture("ubilling_aiu.json"))
            )
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(readFixture("ubilling_default.json"))
            )
            server.start()

            var nowMs = 1_000_000L
            val provider = UbillingAlertsProvider(
                client = client,
                baseUrl = server.url("/aerialalerts/").toString(),
                minFetchIntervalMs = UbillingAlertsProvider.MIN_FETCH_INTERVAL_MS,
                clockMs = { nowMs }
            )

            val first = provider.fetchAll()
            assertThat(first.sourceName).isEqualTo("alerts.in.ua API")
            assertThat(first.statusFor("kyiv_city").changedAtMs).isNull()
            assertThat(server.requestCount).isEqualTo(2)

            val primaryReq = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            val fallbackReq = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            assertThat(primaryReq.path).isEqualTo("/aerialalerts/")
            assertThat(fallbackReq.path).isEqualTo("/aerialalerts/?source=aiu")
            assertThat(fallbackReq.getHeader("User-Agent")).isEqualTo(UbillingAlertsProvider.USER_AGENT)
            assertThat(fallbackReq.getHeader("Accept")).isEqualTo("application/json")

            // Within minimum polite interval: must return cached snapshot without another HTTP call
            nowMs += 5_000L
            val cached = provider.fetchAll()
            assertThat(cached).isEqualTo(first)
            assertThat(server.requestCount).isEqualTo(2)

            // Past cooldown: fetches fresh snapshot from primary endpoint
            nowMs += UbillingAlertsProvider.MIN_FETCH_INTERVAL_MS
            val refreshed = provider.fetchAll()
            assertThat(refreshed.sourceName).isEqualTo("Vadym Klymenko API (default)")
            assertThat(server.requestCount).isEqualTo(3)
        } finally {
            server.shutdown()
            client.connectionPool.evictAll()
        }
    }

    @Test
    fun alertsInUaProvider_sendsBearerAndPoliteHeadersViaMockWebServer() = runTest {
        val server = MockWebServer()
        val client = OkHttpClient()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{"alerts":[{"id":1,"location_uid":22,"location_oblast_uid":22,"location_type":"oblast","alert_type":"air_raid","started_at":"2026-12-04T11:30:00Z"}]}"""
                    )
            )
            server.start()

            val emptyTokenProvider = AlertsInUaProvider(
                client = client,
                tokenProvider = { "   " },
                baseUrl = server.url("/v1/alerts/active.json").toString()
            )
            val missingTokenError = runCatching { emptyTokenProvider.fetchAll() }.exceptionOrNull()
            assertThat(missingTokenError).isInstanceOf(IllegalStateException::class.java)
            assertThat(server.requestCount).isEqualTo(0)

            val provider = AlertsInUaProvider(
                client = client,
                tokenProvider = { "  test-personal-token  " },
                baseUrl = server.url("/v1/alerts/active.json").toString(),
                clockMs = { 1_796_385_600_000L }
            )
            val snapshot = provider.fetchAll()
            val recorded = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))

            assertThat(recorded.method).isEqualTo("GET")
            assertThat(recorded.getHeader("Authorization")).isEqualTo("Bearer test-personal-token")
            assertThat(recorded.getHeader("User-Agent")).isEqualTo(UbillingAlertsProvider.USER_AGENT)
            assertThat(recorded.getHeader("Accept")).isEqualTo("application/json")
            assertThat(snapshot.statusFor("kharkiv").state).isEqualTo(AlertState.ACTIVE)
        } finally {
            server.shutdown()
            client.connectionPool.evictAll()
        }
    }
}

class UkraineMapLoaderTest {

    @Test
    fun loadsRealUkraineMapFixture_has25OblastPolygonsAnd2Cities() {
        val map = UkraineMapLoader.loadFromJson(readFixture("ukraine_map.json"))

        assertThat(map.width).isEqualTo(1000.0f)
        assertThat(map.height).isWithin(0.05f).of(668.7f)
        assertThat(map.regions).hasSize(25)
        assertThat(map.cities).hasSize(2)
        assertThat(map.cities.map { it.id }).containsExactly("kyiv_city", "sevastopol")

        for (region in map.regions) {
            assertThat(region.polygons).isNotEmpty()
            for (polygon in region.polygons) {
                assertThat(polygon.size).isAtLeast(3)
            }
        }

        val allMapRegionIds = (map.regions.map { it.id } + map.cities.map { it.id }).toSet()
        assertThat(allMapRegionIds).containsExactlyElementsIn(UkraineRegions.byId.keys)
    }

    @Test
    fun hitTest_hitsKyivCityPinAtKyivCoordsAndPrioritizesOverOblast() {
        val map = UkraineMapLoader.loadFromJson(readFixture("ukraine_map.json"))
        val kyivCity = map.cities.first { it.id == "kyiv_city" }
        val sevastopol = map.cities.first { it.id == "sevastopol" }

        assertThat(UkraineMapLoader.hitTest(map, kyivCity.cx, kyivCity.cy))
            .isEqualTo("kyiv_city")
        assertThat(UkraineMapLoader.hitTest(map, kyivCity.cx + 5f, kyivCity.cy + 5f))
            .isEqualTo("kyiv_city")

        assertThat(UkraineMapLoader.hitTest(map, sevastopol.cx, sevastopol.cy))
            .isEqualTo("sevastopol")

        // Point inside Kyiv Oblast outside Kyiv city pin hit radius
        assertThat(UkraineMapLoader.hitTest(map, 458.6f, 220.0f))
            .isEqualTo("kyiv_oblast")
    }

    @Test
    fun hitTest_hitsLvivOblastAtLvivCentroid() {
        val map = UkraineMapLoader.loadFromJson(readFixture("ukraine_map.json"))
        val lviv = map.regions.first { it.id == "lviv" }
        val kharkiv = map.regions.first { it.id == "kharkiv" }
        val crimea = map.regions.first { it.id == "crimea" }

        assertThat(UkraineMapLoader.hitTest(map, lviv.cx, lviv.cy)).isEqualTo("lviv")
        assertThat(UkraineMapLoader.hitTest(map, kharkiv.cx, kharkiv.cy)).isEqualTo("kharkiv")
        assertThat(UkraineMapLoader.hitTest(map, crimea.cx, crimea.cy)).isEqualTo("crimea")
    }

    @Test
    fun hitTest_returnsNullOutsideUkraine() {
        val map = UkraineMapLoader.loadFromJson(readFixture("ukraine_map.json"))

        assertThat(UkraineMapLoader.hitTest(map, 10f, 10f)).isNull()
        assertThat(UkraineMapLoader.hitTest(map, 990f, 650f)).isNull()
        assertThat(UkraineMapLoader.hitTest(map, -50f, -50f)).isNull()
        assertThat(UkraineMapLoader.hitTest(map, 1050f, 300f)).isNull()

        assertThat(
            UkraineMapLoader.isPointInPolygon(
                x = 5f,
                y = 5f,
                polygon = listOf(listOf(0f, 0f), listOf(10f, 10f))
            )
        ).isFalse()
    }
}

class AlertStatsCalculatorTest {

    @Test
    fun nightOverlapMinutes_pureDaytimeIsZero() {
        val middayStart = kyivEpochMs(2026, 12, 4, 10, 0)
        val middayEnd = kyivEpochMs(2026, 12, 4, 15, 30)
        assertThat(AlertStatsCalculator.nightOverlapMinutes(middayStart, middayEnd)).isEqualTo(0)

        // Exact daytime boundary 07:00 to 23:00
        val boundaryStart = kyivEpochMs(2026, 12, 4, 7, 0)
        val boundaryEnd = kyivEpochMs(2026, 12, 4, 23, 0)
        assertThat(AlertStatsCalculator.nightOverlapMinutes(boundaryStart, boundaryEnd)).isEqualTo(0)

        // Degenerate reversed / zero-length intervals
        assertThat(AlertStatsCalculator.nightOverlapMinutes(middayEnd, middayStart)).isEqualTo(0)
        assertThat(AlertStatsCalculator.nightOverlapMinutes(middayStart, middayStart)).isEqualTo(0)
    }

    @Test
    fun nightOverlapMinutes_fullNightWindowIs480Minutes() {
        val start = kyivEpochMs(2026, 12, 3, 23, 0)
        val end = kyivEpochMs(2026, 12, 4, 7, 0)

        assertThat(AlertStatsCalculator.nightOverlapMinutes(start, end)).isEqualTo(480)
    }

    @Test
    fun nightOverlapMinutes_crossingMidnight2200To0130Is150Minutes() {
        val start = kyivEpochMs(2026, 12, 3, 22, 0)
        val end = kyivEpochMs(2026, 12, 4, 1, 30)

        assertThat(AlertStatsCalculator.nightOverlapMinutes(start, end)).isEqualTo(150)

        val morningStart = kyivEpochMs(2026, 12, 4, 5, 45)
        val morningEnd = kyivEpochMs(2026, 12, 4, 8, 15)
        assertThat(AlertStatsCalculator.nightOverlapMinutes(morningStart, morningEnd)).isEqualTo(75)
    }

    @Test
    fun nightOverlapMinutes_multiDaySpanAccumulatesAllNights() {
        // Dec 1 22:00 -> Dec 4 02:00 spans:
        // Night 1 (Dec 1 23:00 - Dec 2 07:00) = 480m
        // Night 2 (Dec 2 23:00 - Dec 3 07:00) = 480m
        // Night 3 (Dec 3 23:00 - Dec 4 02:00) = 180m
        // Total = 1140m
        val start = kyivEpochMs(2026, 12, 1, 22, 0)
        val end = kyivEpochMs(2026, 12, 4, 2, 0)

        assertThat(AlertStatsCalculator.nightOverlapMinutes(start, end)).isEqualTo(1140)
    }

    @Test
    fun computeStats_calculatesTotalsLongestOngoingAndDailyBuckets() {
        val nowMs = kyivEpochMs(2026, 12, 4, 12, 0)
        val events = listOf(
            // Outside 3-day window (Dec 2..Dec 4) -> ignored
            AlertHistoryEvent(
                id = 1,
                regionId = "kyiv_city",
                startedAtMs = kyivEpochMs(2026, 12, 1, 10, 0),
                endedAtMs = kyivEpochMs(2026, 12, 1, 11, 0),
                threatType = ThreatType.AIR_RAID
            ),
            // Dec 2 daytime: 60m total, 0m night
            AlertHistoryEvent(
                id = 2,
                regionId = "kyiv_city",
                startedAtMs = kyivEpochMs(2026, 12, 2, 14, 0),
                endedAtMs = kyivEpochMs(2026, 12, 2, 15, 0),
                threatType = ThreatType.AIR_RAID
            ),
            // Dec 2 22:30 -> Dec 3 01:00: 150m total (longest), 120m night
            AlertHistoryEvent(
                id = 3,
                regionId = "kyiv_city",
                startedAtMs = kyivEpochMs(2026, 12, 2, 22, 30),
                endedAtMs = kyivEpochMs(2026, 12, 3, 1, 0),
                threatType = ThreatType.AIR_RAID
            ),
            // Dec 4 05:00 -> 06:30: 90m total, 90m night
            AlertHistoryEvent(
                id = 4,
                regionId = "kyiv_city",
                startedAtMs = kyivEpochMs(2026, 12, 4, 5, 0),
                endedAtMs = kyivEpochMs(2026, 12, 4, 6, 30),
                threatType = ThreatType.AIR_RAID
            ),
            // Dec 4 ongoing alert (endedAtMs = null): 11:15 -> 12:00 = 45m total, 0m night
            AlertHistoryEvent(
                id = 5,
                regionId = "kyiv_city",
                startedAtMs = kyivEpochMs(2026, 12, 4, 11, 15),
                endedAtMs = null,
                threatType = ThreatType.AIR_RAID
            )
        )

        val stats = AlertStatsCalculator.computeStats(
            events = events,
            days = 3,
            nowMs = nowMs
        )

        assertThat(stats.alertCount).isEqualTo(4)
        assertThat(stats.longestMinutes).isEqualTo(150)
        assertThat(stats.totalAlertMinutes).isEqualTo(345)
        assertThat(stats.nightAlertMinutes).isEqualTo(210)
        assertThat(stats.dailyMinutes).hasSize(3)

        val day1 = stats.dailyMinutes[0]
        assertThat(day1.dateIso).isEqualTo("2026-12-02")
        assertThat(day1.dayLabel).isEqualTo("02.12")
        assertThat(day1.totalMinutes).isEqualTo(150)
        assertThat(day1.nightMinutes).isEqualTo(60)

        val day2 = stats.dailyMinutes[1]
        assertThat(day2.dateIso).isEqualTo("2026-12-03")
        assertThat(day2.dayLabel).isEqualTo("03.12")
        assertThat(day2.totalMinutes).isEqualTo(60)
        assertThat(day2.nightMinutes).isEqualTo(60)

        val day3 = stats.dailyMinutes[2]
        assertThat(day3.dateIso).isEqualTo("2026-12-04")
        assertThat(day3.dayLabel).isEqualTo("04.12")
        assertThat(day3.totalMinutes).isEqualTo(135)
        assertThat(day3.nightMinutes).isEqualTo(90)
    }

    @Test
    fun computeStats_mergesOverlappingIntervalsWithoutDoubleCounting() {
        val nowMs = kyivEpochMs(2026, 12, 4, 14, 0)
        val events = listOf(
            AlertHistoryEvent(
                id = 1,
                regionId = "kharkiv",
                startedAtMs = kyivEpochMs(2026, 12, 4, 10, 0),
                endedAtMs = kyivEpochMs(2026, 12, 4, 11, 0)
            ),
            AlertHistoryEvent(
                id = 2,
                regionId = "kharkiv",
                startedAtMs = kyivEpochMs(2026, 12, 4, 10, 30),
                endedAtMs = kyivEpochMs(2026, 12, 4, 11, 30)
            )
        )

        val stats = AlertStatsCalculator.computeStats(
            events = events,
            days = 1,
            nowMs = nowMs
        )

        assertThat(stats.alertCount).isEqualTo(2)
        assertThat(stats.longestMinutes).isEqualTo(60)
        assertThat(stats.totalAlertMinutes).isEqualTo(90)
        assertThat(stats.nightAlertMinutes).isEqualTo(0)

        val emptyStats = AlertStatsCalculator.computeStats(
            events = emptyList(),
            days = 7,
            nowMs = nowMs
        )
        assertThat(emptyStats.alertCount).isEqualTo(0)
        assertThat(emptyStats.totalAlertMinutes).isEqualTo(0)
        assertThat(emptyStats.nightAlertMinutes).isEqualTo(0)
        assertThat(emptyStats.longestMinutes).isEqualTo(0)
        assertThat(emptyStats.dailyMinutes).hasSize(7)
    }

    @Test
    fun isQuietNightNow_evaluatesWrappingCustomAndDisabledWindows() {
        // Default wrapping window: 23:00 -> 07:00
        assertThat(AlertStatsCalculator.isQuietNightNow(kyivEpochMs(2026, 12, 4, 22, 59))).isFalse()
        assertThat(AlertStatsCalculator.isQuietNightNow(kyivEpochMs(2026, 12, 4, 23, 0))).isTrue()
        assertThat(AlertStatsCalculator.isQuietNightNow(kyivEpochMs(2026, 12, 4, 0, 30))).isTrue()
        assertThat(AlertStatsCalculator.isQuietNightNow(kyivEpochMs(2026, 12, 4, 6, 59))).isTrue()
        assertThat(AlertStatsCalculator.isQuietNightNow(kyivEpochMs(2026, 12, 4, 7, 0))).isFalse()
        assertThat(AlertStatsCalculator.isQuietNightNow(kyivEpochMs(2026, 12, 4, 14, 0))).isFalse()

        // Non-wrapping custom window: 01:00 -> 06:00
        assertThat(
            AlertStatsCalculator.isQuietNightNow(
                nowMs = kyivEpochMs(2026, 12, 4, 0, 30),
                nightStartHour = 1,
                nightEndHour = 6
            )
        ).isFalse()
        assertThat(
            AlertStatsCalculator.isQuietNightNow(
                nowMs = kyivEpochMs(2026, 12, 4, 1, 0),
                nightStartHour = 1,
                nightEndHour = 6
            )
        ).isTrue()
        assertThat(
            AlertStatsCalculator.isQuietNightNow(
                nowMs = kyivEpochMs(2026, 12, 4, 5, 59),
                nightStartHour = 1,
                nightEndHour = 6
            )
        ).isTrue()
        assertThat(
            AlertStatsCalculator.isQuietNightNow(
                nowMs = kyivEpochMs(2026, 12, 4, 6, 0),
                nightStartHour = 1,
                nightEndHour = 6
            )
        ).isFalse()

        // Degenerate equal hours disable quiet-night window
        assertThat(
            AlertStatsCalculator.isQuietNightNow(
                nowMs = kyivEpochMs(2026, 12, 4, 23, 30),
                nightStartHour = 23,
                nightEndHour = 23
            )
        ).isFalse()
    }
}
