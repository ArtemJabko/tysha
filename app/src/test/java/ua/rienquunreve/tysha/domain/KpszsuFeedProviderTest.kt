package ua.rienquunreve.tysha.domain

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Test
import ua.rienquunreve.tysha.data.provider.KpszsuFeedProvider
import ua.rienquunreve.tysha.domain.threats.AirTargetType
import ua.rienquunreve.tysha.domain.threats.UkraineGazetteer
import java.time.Instant
import kotlin.math.hypot

class KpszsuFeedProviderTest {

    private val fixedNowMs: Long = Instant.parse("2026-12-04T13:40:00Z").toEpochMilli()

    private fun wrapPosts(vararg posts: Triple<String, Long, String>): String = buildString {
        append("<html><body><section class=\"tgme_channel_history\">")
        for ((id, tsMs, bodyHtml) in posts) {
            val iso = Instant.ofEpochMilli(tsMs).toString()
            append(
                """
                <div class="tgme_widget_message_wrap js-widget_message_wrap">
                  <div class="tgme_widget_message js-widget_message" data-post="$id">
                    <div class="tgme_widget_message_bubble">
                      <div class="tgme_widget_message_text js-message_text" dir="auto">$bodyHtml</div>
                      <div class="tgme_widget_message_footer">
                        <a class="tgme_widget_message_date" href="https://t.me/$id">
                          <time datetime="$iso" class="time">15:35</time>
                        </a>
                      </div>
                    </div>
                  </div>
                </div>
                """.trimIndent()
            )
        }
        append("</section></body></html>")
    }

    @Test
    fun parsesDec4JetUavKirovohradToTalneZvenyhorodka() {
        val ts = fixedNowMs - 4 * 60_000L
        val html = wrapPosts(
            Triple(
                "kpszsu/24001",
                ts,
                "Реактивний БпЛА з Кіровоградщини на Черкащину у напрямку Тальне/Звенигородка",
            )
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)

        assertThat(result.fetchedAtMs).isEqualTo(fixedNowMs)
        assertThat(result.recentPosts).hasSize(1)
        assertThat(result.activeTargets).hasSize(1)

        val target = result.activeTargets.single()
        assertThat(target.id).isEqualTo("kpszsu/24001")
        assertThat(target.type).isEqualTo(AirTargetType.JET_UAV)
        assertThat(target.labelUk).isEqualTo("Реактивний Шахед")
        assertThat(target.labelEn).isEqualTo("Jet Shahed UAV")
        assertThat(target.labelRu).isEqualTo("Реактивный Шахед")
        assertThat(target.placeLabel).isEqualTo("Тальне / Звенигородка")
        assertThat(target.sourceChannel).isEqualTo("@kpszsu")

        // Placed right between Talne and Zvenyhorodka in Cherkasy Oblast
        val (talneX, talneY) = UkraineGazetteer.projectLonLat(30.6964, 48.8886)
        val (zvenX, zvenY) = UkraineGazetteer.projectLonLat(30.9675, 49.0703)
        assertThat(target.mapX).isWithin(0.5f).of((talneX + zvenX) / 2f)
        assertThat(target.mapY).isWithin(0.5f).of((talneY + zvenY) / 2f)
        // Heading from Kirovohrad Oblast toward Talne/Zvenyhorodka is WNW (~270..330 deg)
        assertThat(target.bearingDeg).isAtLeast(270f)
        assertThat(target.bearingDeg).isAtMost(330f)
    }

    @Test
    fun parsesDec4JetUavChernihivToNorthKyivHeadingWest() {
        val ts = fixedNowMs - 5 * 60_000L
        val html = wrapPosts(
            Triple(
                "kpszsu/24002",
                ts,
                "Реактивний БпЛА з Чернігівщини на північ Київщини західним курсом",
            )
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(1)

        val target = result.activeTargets.single()
        assertThat(target.type).isEqualTo(AirTargetType.JET_UAV)
        // Explicit "західним курсом" must yield 270f West, not be misled by "на північ Київщини"
        assertThat(target.bearingDeg).isEqualTo(270f)

        val chernihiv = UkraineGazetteer.regions.first { it.nameUk == "Чернігівська область" }
        val kyivOblast = UkraineGazetteer.regions.first { it.nameUk == "Київська область" }
        // Interpolated 0.62 from Chernihiv toward north-shifted Kyiv Oblast -> further north than unshifted midpoint
        val unshiftedY = chernihiv.mapY + (kyivOblast.mapY - chernihiv.mapY) * 0.62f
        assertThat(target.mapY).isLessThan(unshiftedY)
        assertThat(target.mapX).isLessThan(chernihiv.mapX)
        assertThat(target.mapX).isGreaterThan(kyivOblast.mapX)
    }

    @Test
    fun parsesDec4JetUavNearDniproCity() {
        val ts = fixedNowMs - 2 * 60_000L
        val html = wrapPosts(
            Triple(
                "kpszsu/24003",
                ts,
                "Реактивні БпЛА в р-ні Дніпра",
            )
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(1)

        val target = result.activeTargets.single()
        val (dniproX, dniproY) = UkraineGazetteer.projectLonLat(35.0462, 48.4647)
        assertThat(target.type).isEqualTo(AirTargetType.JET_UAV)
        assertThat(target.placeLabel).isEqualTo("Дніпро")
        assertThat(target.mapX).isWithin(0.1f).of(dniproX)
        assertThat(target.mapY).isWithin(0.1f).of(dniproY)
        assertThat(target.bearingDeg).isEqualTo(270f)
    }

    @Test
    fun detectsMissileTypesAndLabels() {
        val ts = fixedNowMs - 3 * 60_000L
        val html = wrapPosts(
            Triple("kpszsu/m1", ts, "Крилата ракета Х-101 на Київ"),
            Triple("kpszsu/m2", ts - 10_000L, "Пуск Калібрів з півдня Одещини на Миколаїв"),
            Triple("kpszsu/m3", ts - 20_000L, "Кинджал у напрямку Старокостянтинова"),
            Triple("kpszsu/m4", ts - 30_000L, "Керована авіаційна ракета Х-59 на Кривий Ріг"),
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(4)
        for (marker in result.activeTargets) {
            assertThat(marker.type).isEqualTo(AirTargetType.MISSILE)
            assertThat(marker.labelUk).isEqualTo("Ракета")
            assertThat(marker.labelEn).isEqualTo("Missile")
            assertThat(marker.labelRu).isEqualTo("Ракета")
        }
    }

    @Test
    fun detectsBallisticAndHighSpeedThreats() {
        val ts = fixedNowMs - 1 * 60_000L
        val html = wrapPosts(
            Triple("kpszsu/b1", ts, "Загроза застосування балістичного озброєння — Харківщина"),
            Triple("kpszsu/b2", ts - 5_000L, "Швидкісна ціль у напрямку Полтави!"),
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(2)
        for (marker in result.activeTargets) {
            assertThat(marker.type).isEqualTo(AirTargetType.BALLISTIC)
            assertThat(marker.labelUk).isEqualTo("Балістика")
            assertThat(marker.labelEn).isEqualTo("Ballistic threat")
            assertThat(marker.labelRu).isEqualTo("Баллистика")
        }
    }

    @Test
    fun detectsKabAndAvoidsSubstringFalsePositive() {
        val ts = fixedNowMs - 2 * 60_000L
        val html = wrapPosts(
            Triple("kpszsu/k1", ts, "Пуски КАБ тактичною авіацією на Сумщину"),
            Triple("kpszsu/k2", ts - 5_000L, "Керовані авіабомби в напрямку Куп'янська"),
            Triple("kpszsu/k3", ts - 10_000L, "Засідання кабінету міністрів у Києві"),
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(2)
        assertThat(result.activeTargets.map { it.id }).containsExactly("kpszsu/k1", "kpszsu/k2")
        for (marker in result.activeTargets) {
            assertThat(marker.type).isEqualTo(AirTargetType.KAB)
            assertThat(marker.labelUk).isEqualTo("КАБ")
            assertThat(marker.labelEn).isEqualTo("Guided bomb (KAB)")
            assertThat(marker.labelRu).isEqualTo("КАБ")
        }
        val nonKabPost = result.recentPosts.first { it.id == "kpszsu/k3" }
        assertThat(nonKabPost.detectedType).isEqualTo(AirTargetType.UNKNOWN)
    }

    @Test
    fun distinguishesReconUavFromStrikeShahedUav() {
        val ts = fixedNowMs - 4 * 60_000L
        val html = wrapPosts(
            Triple("kpszsu/r1", ts, "Розвідувальний БпЛА в районі Запоріжжя"),
            Triple("kpszsu/u1", ts - 10_000L, "Ударний БпЛА типу Шахед на Черкащині"),
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(2)

        val recon = result.activeTargets.first { it.id == "kpszsu/r1" }
        assertThat(recon.type).isEqualTo(AirTargetType.RECON)
        assertThat(recon.labelUk).isEqualTo("Розвід. БпЛА")
        assertThat(recon.labelEn).isEqualTo("Recon UAV")
        assertThat(recon.labelRu).isEqualTo("Развед. БпЛА")

        val uav = result.activeTargets.first { it.id == "kpszsu/u1" }
        assertThat(uav.type).isEqualTo(AirTargetType.UAV)
        assertThat(uav.labelUk).isEqualTo("БпЛА / Шахед")
        assertThat(uav.labelEn).isEqualTo("Shahed UAV")
        assertThat(uav.labelRu).isEqualTo("БпЛА / Шахед")
    }

    @Test
    fun filtersStalePostsOlderThan25MinutesFromActiveTargetsOnly() {
        val freshTs = fixedNowMs - (25 * 60_000L - 1_000L) // 24m59s ago
        val staleTs = fixedNowMs - (25 * 60_000L + 1_000L) // 25m01s ago
        val html = wrapPosts(
            Triple("kpszsu/fresh", freshTs, "БпЛА в районі Львова"),
            Triple("kpszsu/stale", staleTs, "БпЛА в районі Тернополя"),
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets.map { it.id }).containsExactly("kpszsu/fresh")
        assertThat(result.recentPosts.map { it.id }).containsExactly("kpszsu/fresh", "kpszsu/stale")
        assertThat(result.recentPosts.first { it.id == "kpszsu/stale" }.detectedType)
            .isEqualTo(AirTargetType.UAV)
    }

    @Test
    fun excludesVidbiyChystoAndSummaryPostsFromActiveMarkersButKeepsRecentPosts() {
        val ts = fixedNowMs - 3 * 60_000L
        val html = wrapPosts(
            Triple("kpszsu/clear1", ts, "🟢 Відбій загрози застосування ударних БпЛА у Київській області!"),
            Triple("kpszsu/clear2", ts - 10_000L, "У небі над Одещиною чисто."),
            Triple("kpszsu/sum1", ts - 20_000L, "⚡ ЗБИТО 48 ІЗ 60 УДАРНИХ БПЛА. Протиповітряною обороною збито цілі на Київщині та Харківщині."),
            Triple("kpszsu/live", ts - 30_000L, "Ударний БпЛА у напрямку Вінниці."),
        )

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets.map { it.id }).containsExactly("kpszsu/live")
        assertThat(result.recentPosts).hasSize(4)
        assertThat(result.recentPosts.first { it.id == "kpszsu/clear1" }.detectedType)
            .isEqualTo(AirTargetType.UNKNOWN)
    }

    @Test
    fun stripsHtmlDecodesEntitiesAndIgnoresQuotedReplyPreview() {
        val ts = fixedNowMs - 2 * 60_000L
        val iso = Instant.ofEpochMilli(ts).toString()
        val html = """
            <div class="tgme_widget_message_wrap">
              <div class="tgme_widget_message" data-post="kpszsu/24099">
                <a class="tgme_widget_message_reply">
                  <div class="tgme_widget_message_text js-message_reply_text">Стара цитата про балістику на Львів</div>
                </a>
                <div class="tgme_widget_message_text js-message_text" dir="auto">
                  <b>БпЛА</b>&nbsp;в р-ні Кам&#39;янського &amp; &quot;Слов&#039;янська&quot;<br/>&lt;курс&gt; західний
                </div>
                <time datetime="$iso"></time>
              </div>
            </div>
        """.trimIndent()

        val result = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        assertThat(result.activeTargets).hasSize(1)
        val target = result.activeTargets.single()
        assertThat(target.type).isEqualTo(AirTargetType.UAV)
        assertThat(target.rawText).isEqualTo("БпЛА в р-ні Кам'янського & \"Слов'янська\"\n<курс> західний")
        assertThat(target.bearingDeg).isEqualTo(270f)
    }

    @Test
    fun parsesAllEightUkrainianCompassBearingsAndIgnoresPositionalPrefixes() {
        assertThat(UkraineGazetteer.parseCompassBearing("північним курсом")).isEqualTo(0f)
        assertThat(UkraineGazetteer.parseCompassBearing("рухається на північ")).isEqualTo(0f)
        assertThat(UkraineGazetteer.parseCompassBearing("північно-східним курсом")).isEqualTo(45f)
        assertThat(UkraineGazetteer.parseCompassBearing("східним курсом")).isEqualTo(90f)
        assertThat(UkraineGazetteer.parseCompassBearing("летить на схід")).isEqualTo(90f)
        assertThat(UkraineGazetteer.parseCompassBearing("південно-східним курсом")).isEqualTo(135f)
        assertThat(UkraineGazetteer.parseCompassBearing("південним курсом")).isEqualTo(180f)
        assertThat(UkraineGazetteer.parseCompassBearing("курс на південь")).isEqualTo(180f)
        assertThat(UkraineGazetteer.parseCompassBearing("південно-західним курсом")).isEqualTo(225f)
        assertThat(UkraineGazetteer.parseCompassBearing("західним курсом")).isEqualTo(270f)
        assertThat(UkraineGazetteer.parseCompassBearing("на захід")).isEqualTo(270f)
        assertThat(UkraineGazetteer.parseCompassBearing("північно-західним курсом")).isEqualTo(315f)

        // Positional prefixes describing part of an oblast must not be misread as flight heading
        assertThat(UkraineGazetteer.parseCompassBearing("БпЛА на північ Київщини")).isNull()
        assertThat(UkraineGazetteer.parseCompassBearing("БпЛА у північно-східній частині Сумщини")).isNull()
    }

    @Test
    fun calculatesBearingBetweenInMapCoordinateSpace() {
        // Map Y increases downward (South): North is dy < 0, East is dx > 0
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 500f, 200f)).isWithin(0.01f).of(0f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 600f, 200f)).isWithin(0.01f).of(45f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 600f, 300f)).isWithin(0.01f).of(90f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 600f, 400f)).isWithin(0.01f).of(135f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 500f, 400f)).isWithin(0.01f).of(180f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 400f, 400f)).isWithin(0.01f).of(225f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 400f, 300f)).isWithin(0.01f).of(270f)
        assertThat(UkraineGazetteer.bearingBetween(500f, 300f, 400f, 200f)).isWithin(0.01f).of(315f)
    }

    @Test
    fun allGazetteerPlacesProjectWithinUkraineMapBoundsAndSupportCardinalOffsets() {
        // 25 oblasts/AR Crimea + Kyiv + Sevastopol = 27 regions; plus 90+ cities
        assertThat(UkraineGazetteer.regions).hasSize(25)
        assertThat(UkraineGazetteer.cities.size).isAtLeast(90)

        for (place in UkraineGazetteer.allPlaces) {
            assertThat(place.mapX).isAtLeast(0f)
            assertThat(place.mapX).isAtMost(UkraineGazetteer.MAP_WIDTH)
            assertThat(place.mapY).isAtLeast(0f)
            assertThat(place.mapY).isAtMost(UkraineGazetteer.MAP_HEIGHT)
        }

        // Verify exact Kyiv projection aligns with ukraine_map.json (465.5, 160.6)
        val kyiv = UkraineGazetteer.cities.first { it.nameUk == "Київ" }
        assertThat(kyiv.mapX).isWithin(0.5f).of(465.5f)
        assertThat(kyiv.mapY).isWithin(0.5f).of(160.6f)

        // Verify cardinal offsets shift oblast points in the right direction
        val kyivOblastBase = UkraineGazetteer.regions.first { it.nameUk == "Київська область" }
        val northKyiv = UkraineGazetteer.findOrderedMatches("на північ Київщини").single()
        assertThat(northKyiv.mapY).isLessThan(kyivOblastBase.mapY - 20f)

        val odesaBase = UkraineGazetteer.regions.first { it.nameUk == "Одеська область" }
        val southOdesa = UkraineGazetteer.findOrderedMatches("південь Одещини").single()
        assertThat(southOdesa.mapY).isGreaterThan(odesaBase.mapY + 20f)

        // Verify informal oblast aliases
        assertThat(UkraineGazetteer.findOrderedMatches("Прикарпаття").single().nameUk)
            .isEqualTo("Івано-Франківська область")
        assertThat(UkraineGazetteer.findOrderedMatches("Буковини").single().nameUk)
            .isEqualTo("Чернівецька область")
        assertThat(UkraineGazetteer.findOrderedMatches("Волині").single().nameUk)
            .isEqualTo("Волинська область")
    }

    @Test
    fun appliesDeterministicJitterWhenMultipleTargetsShareExactCoordinates() {
        val ts = fixedNowMs - 2 * 60_000L
        val html = wrapPosts(
            Triple("kpszsu/d1", ts, "Реактивні БпЛА в р-ні Дніпра"),
            Triple("kpszsu/d2", ts - 30_000L, "Ударні БпЛА в р-ні Дніпра"),
            Triple("kpszsu/d3", ts - 60_000L, "БпЛА в р-ні Дніпра"),
        )

        val firstRun = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)
        val secondRun = KpszsuFeedProvider.parseHtml(html, nowMs = fixedNowMs)

        assertThat(firstRun.activeTargets).hasSize(3)
        assertThat(firstRun.activeTargets.map { it.mapX to it.mapY })
            .isEqualTo(secondRun.activeTargets.map { it.mapX to it.mapY })

        // Pairwise separation must prevent icons from stacking invisibly
        val pts = firstRun.activeTargets
        for (i in pts.indices) {
            for (j in i + 1 until pts.size) {
                val dist = hypot((pts[i].mapX - pts[j].mapX).toDouble(), (pts[i].mapY - pts[j].mapY).toDouble())
                assertThat(dist).isAtLeast(6.0)
            }
        }
    }

    @Test
    fun demoResultProvidesValidInBoundsTargetsAndPosts() {
        val demo = KpszsuFeedProvider.demoResult(nowMs = fixedNowMs)

        assertThat(demo.fetchedAtMs).isEqualTo(fixedNowMs)
        assertThat(demo.activeTargets.size).isAtLeast(4)
        assertThat(demo.recentPosts.size).isGreaterThan(demo.activeTargets.size)
        for (target in demo.activeTargets) {
            assertThat(target.mapX).isAtLeast(0f)
            assertThat(target.mapX).isAtMost(UkraineGazetteer.MAP_WIDTH)
            assertThat(target.mapY).isAtLeast(0f)
            assertThat(target.mapY).isAtMost(UkraineGazetteer.MAP_HEIGHT)
            assertThat(target.bearingDeg).isAtLeast(0f)
            assertThat(target.bearingDeg).isLessThan(360f)
            assertThat(target.type).isNotEqualTo(AirTargetType.UNKNOWN)
        }
    }

    @Test
    fun fetchUsesPoliteUserAgentAndCachesFor30Seconds() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val html = wrapPosts(
                Triple("kpszsu/net1", fixedNowMs - 60_000L, "Реактивні БпЛА в р-ні Дніпра")
            )
            server.enqueue(MockResponse().setResponseCode(200).setBody(html))
            server.enqueue(MockResponse().setResponseCode(200).setBody(html))

            val provider = KpszsuFeedProvider(
                client = OkHttpClient(),
                baseUrl = server.url("/s/kpszsu").toString(),
            )

            val r1 = provider.fetch(nowMs = fixedNowMs)
            val r2 = provider.fetch(nowMs = fixedNowMs + 15_000L) // within 30s cache TTL
            val r3 = provider.fetch(nowMs = fixedNowMs + 31_000L) // past 30s cache TTL

            assertThat(r1.activeTargets).hasSize(1)
            assertThat(r2).isEqualTo(r1)
            assertThat(r3.activeTargets).hasSize(1)
            assertThat(server.requestCount).isEqualTo(2)

            val recorded = server.takeRequest()
            assertThat(recorded.getHeader("User-Agent")).isEqualTo(KpszsuFeedProvider.USER_AGENT)
        } finally {
            server.shutdown()
        }
    }
}
