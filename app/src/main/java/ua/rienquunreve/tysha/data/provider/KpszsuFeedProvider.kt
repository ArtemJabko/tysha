package ua.rienquunreve.tysha.data.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import ua.rienquunreve.tysha.domain.threats.AirForcePost
import ua.rienquunreve.tysha.domain.threats.AirTargetMarker
import ua.rienquunreve.tysha.domain.threats.AirTargetType
import ua.rienquunreve.tysha.domain.threats.GeoMatch
import ua.rienquunreve.tysha.domain.threats.GeoPoint
import ua.rienquunreve.tysha.domain.threats.KpszsuFeedResult
import ua.rienquunreve.tysha.domain.threats.UkraineGazetteer
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Reads the official public Ukrainian Air Force Telegram web preview (`https://t.me/s/kpszsu`),
 * which broadcasts public civil-defense warnings without authentication.
 */
class KpszsuFeedProvider(
    private val client: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val mutex = Mutex()
    private var cachedResult: KpszsuFeedResult? = null
    private var cachedAtMs: Long = Long.MIN_VALUE

    suspend fun fetch(nowMs: Long = System.currentTimeMillis()): KpszsuFeedResult = mutex.withLock {
        val cached = cachedResult
        if (cached != null && nowMs >= cachedAtMs && (nowMs - cachedAtMs) < CACHE_TTL_MS) {
            return@withLock cached
        }

        val html = withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(baseUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "uk-UA,uk;q=0.9")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} fetching $baseUrl")
                }
                response.body?.string().orEmpty()
            }
        }

        val parsed = Companion.parseHtml(html, nowMs)
        cachedResult = parsed
        cachedAtMs = nowMs
        parsed
    }

    fun parseHtml(html: String, nowMs: Long = System.currentTimeMillis()): KpszsuFeedResult =
        Companion.parseHtml(html, nowMs)

    fun demoResult(nowMs: Long = System.currentTimeMillis()): KpszsuFeedResult =
        Companion.demoResult(nowMs)

    companion object {
        const val DEFAULT_BASE_URL: String = "https://t.me/s/kpszsu"
        const val SOURCE_CHANNEL: String = "@kpszsu"
        const val USER_AGENT: String = "Tysha/1.2 (+https://rienquunreve.com)"
        const val CACHE_TTL_MS: Long = 30_000L
        const val ACTIVE_WINDOW_MS: Long = 25 * 60_000L

        private const val MAX_FUTURE_SKEW_MS: Long = 5 * 60_000L
        private const val MAX_RECENT_POSTS: Int = 30
        private const val TRAJECTORY_INTERPOLATION: Float = 0.62f
        private const val DEFAULT_BEARING_DEG: Float = 270f
        private const val COLLISION_THRESHOLD_PX: Float = 6f
        private const val MAP_MARGIN: Float = 8f

        private val MESSAGE_WRAP_REGEX = Regex(
            """<div\b[^>]*\bclass=["'][^"']*\btgme_widget_message_wrap\b[^"']*["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        private val MESSAGE_FALLBACK_REGEX = Regex(
            """<div\b[^>]*\bclass=["'][^"']*\btgme_widget_message\b[^"']*["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        private val DATA_POST_REGEX = Regex("""\bdata-post=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val TIME_DATETIME_REGEX = Regex(
            """<time\b[^>]*\bdatetime=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
        private val MESSAGE_TEXT_OPEN_REGEX = Regex(
            """<div\b[^>]*\bclass=["'][^"']*\btgme_widget_message_text\b[^"']*["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        private val DIV_TAG_REGEX = Regex("""<(/)?div\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val BR_OR_P_CLOSE_REGEX = Regex("""<br\s*/?>|</p>""", RegexOption.IGNORE_CASE)
        private val ANY_HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val HTML_ENTITY_REGEX = Regex("""&(?:#(\d+)|#x([0-9a-fA-F]+)|([a-zA-Z]+));""")
        private val MULTI_SPACE_REGEX = Regex("""[ \t]+""")
        private val MULTI_NEWLINE_REGEX = Regex("""\n{3,}""")

        private val KAB_REGEX = Regex("""(?<![а-яіїєґa-z])каб(?:и|ів|ами|ах|ам|ом|у)?(?![а-яіїєґa-z])""")
        private val MISSILE_CODE_REGEX = Regex("""(?<![а-яіїєґa-z])[хx]-(?:101|59|69|22|31|55|35)(?![0-9])""")
        private val CLEAR_WORD_REGEX = Regex("""(?<![а-яіїєґ])чисто(?![а-яіїєґ])""")
        private val SHOT_DOWN_COUNT_REGEX = Regex("""(?<![а-яіїєґ])збито\s+\d+""")
        private val TRAJECTORY_BETWEEN_REGEX = Regex(
            """(?<![а-яіїєґ])(?:на|до|через|у\s+напрямку|в\s+напрямку|напрямок|напрямком|курс(?:ом)?)(?![а-яіїєґ])|→|->"""
        )
        private val ORIGIN_PREFIX_REGEX = Regex("""(?<![а-яіїєґ])(?:з|із|зі|від)\s*$""")
        private val SLASH_ONLY_REGEX = Regex("""^\s*/\s*$""")
        private val WORD_CHAR_REGEX = Regex("""[А-Яа-яІіЇїЄєҐґA-Za-z0-9]{2,}""")

        private data class RawPost(
            val id: String,
            val timestampMs: Long,
            val text: String,
        )

        private data class Placement(
            val mapX: Float,
            val mapY: Float,
            val bearingDeg: Float,
            val placeLabel: String,
        )

        private data class TargetLabels(
            val uk: String,
            val en: String,
            val ru: String,
        )

        fun parseHtml(html: String, nowMs: Long = System.currentTimeMillis()): KpszsuFeedResult {
            if (html.isBlank()) {
                return KpszsuFeedResult(
                    fetchedAtMs = nowMs,
                    activeTargets = emptyList(),
                    recentPosts = emptyList(),
                )
            }

            val rawPosts = extractRawPosts(html)
                .distinctBy { it.id }
                .sortedByDescending { it.timestampMs }

            val recentPosts = ArrayList<AirForcePost>(minOf(rawPosts.size, MAX_RECENT_POSTS))
            val activeTargets = ArrayList<AirTargetMarker>()
            val placedCoords = ArrayList<Pair<Float, Float>>()

            for (post in rawPosts) {
                val inactiveOrSummary = isInactiveOrSummaryPost(post.text)
                val detectedType = if (inactiveOrSummary) {
                    AirTargetType.UNKNOWN
                } else {
                    detectTargetType(post.text)
                }

                val geoMatches = UkraineGazetteer.findOrderedGeoMatches(post.text)
                val placement = if (geoMatches.isNotEmpty()) {
                    resolvePlacement(post.text, geoMatches)
                } else {
                    null
                }

                if (recentPosts.size < MAX_RECENT_POSTS) {
                    recentPosts.add(
                        AirForcePost(
                            id = post.id,
                            timestampMs = post.timestampMs,
                            text = post.text,
                            detectedType = detectedType,
                            placeLabel = placement?.placeLabel.orEmpty(),
                            sourceChannel = SOURCE_CHANNEL,
                        )
                    )
                }

                val ageMs = nowMs - post.timestampMs
                val isFresh = post.timestampMs > 0L &&
                    ageMs >= -MAX_FUTURE_SKEW_MS &&
                    ageMs <= ACTIVE_WINDOW_MS

                if (isFresh && !inactiveOrSummary && detectedType != AirTargetType.UNKNOWN && placement != null) {
                    val (finalX, finalY) = applyDeterministicJitter(
                        x = placement.mapX,
                        y = placement.mapY,
                        placed = placedCoords,
                    )
                    placedCoords.add(finalX to finalY)

                    val labels = labelsFor(detectedType)
                    activeTargets.add(
                        AirTargetMarker(
                            id = post.id,
                            type = detectedType,
                            labelUk = labels.uk,
                            labelEn = labels.en,
                            labelRu = labels.ru,
                            rawText = post.text,
                            placeLabel = placement.placeLabel,
                            mapX = finalX,
                            mapY = finalY,
                            bearingDeg = placement.bearingDeg,
                            timestampMs = post.timestampMs,
                            sourceChannel = SOURCE_CHANNEL,
                        )
                    )
                }
            }

            return KpszsuFeedResult(
                fetchedAtMs = nowMs,
                activeTargets = activeTargets,
                recentPosts = recentPosts,
            )
        }

        fun demoResult(nowMs: Long = System.currentTimeMillis()): KpszsuFeedResult {
            fun isoAtOffset(minutesAgo: Long): String =
                Instant.ofEpochMilli(nowMs - minutesAgo * 60_000L).toString()

            val demoHtml = buildString {
                appendMessageBlock(
                    postId = "kpszsu/demo-1",
                    isoTime = isoAtOffset(3),
                    body = "⚠️ Реактивний БпЛА з Кіровоградщини на Черкащину у напрямку Тальне/Звенигородка.",
                )
                appendMessageBlock(
                    postId = "kpszsu/demo-2",
                    isoTime = isoAtOffset(6),
                    body = "⚠️ Реактивний БпЛА з Чернігівщини на північ Київщини західним курсом.",
                )
                appendMessageBlock(
                    postId = "kpszsu/demo-3",
                    isoTime = isoAtOffset(9),
                    body = "⚠️ Реактивні БпЛА в р-ні Дніпра.",
                )
                appendMessageBlock(
                    postId = "kpszsu/demo-4",
                    isoTime = isoAtOffset(12),
                    body = "🚀 Крилата ракета Х-101 з півдня Одещини у напрямку Вінниці.",
                )
                appendMessageBlock(
                    postId = "kpszsu/demo-5",
                    isoTime = isoAtOffset(15),
                    body = "💣 Пуски КАБ тактичною авіацією на Харківщину.",
                )
                appendMessageBlock(
                    postId = "kpszsu/demo-6",
                    isoTime = isoAtOffset(20),
                    body = "🟢 Відбій загрози застосування балістичного озброєння по областях.",
                )
            }
            return parseHtml(demoHtml, nowMs)
        }

        private fun StringBuilder.appendMessageBlock(postId: String, isoTime: String, body: String) {
            append("""<div class="tgme_widget_message_wrap">""")
            append("""<div class="tgme_widget_message" data-post="$postId">""")
            append("""<div class="tgme_widget_message_text js-message_text" dir="auto">$body</div>""")
            append("""<time datetime="$isoTime"></time>""")
            append("""</div></div>""")
        }

        private fun extractRawPosts(html: String): List<RawPost> {
            val wrapStarts = MESSAGE_WRAP_REGEX.findAll(html).map { it.range.first }.toList()
            val starts = if (wrapStarts.isNotEmpty()) {
                wrapStarts
            } else {
                MESSAGE_FALLBACK_REGEX.findAll(html).map { it.range.first }.toList()
            }
            if (starts.isEmpty()) return emptyList()

            val posts = ArrayList<RawPost>(starts.size)
            for (i in starts.indices) {
                val blockStart = starts[i]
                val blockEnd = if (i + 1 < starts.size) starts[i + 1] else html.length
                val block = html.substring(blockStart, blockEnd)

                val postId = DATA_POST_REGEX.find(block)?.groupValues?.getOrNull(1)?.trim()
                if (postId.isNullOrEmpty()) continue

                val rawTextHtml = extractMessageTextInnerHtml(block) ?: continue
                val cleanText = cleanHtmlToText(rawTextHtml)
                if (isSpamOrEmpty(cleanText)) continue

                val timestampMs = TIME_DATETIME_REGEX.find(block)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.let(::parseIsoTimestampMs)
                    ?: 0L

                posts.add(RawPost(id = postId, timestampMs = timestampMs, text = cleanText))
            }
            return posts
        }

        private fun extractMessageTextInnerHtml(block: String): String? {
            // Skip reply quote previews (`js-message_reply_text`) and prefer the actual post body.
            val candidateOpen = MESSAGE_TEXT_OPEN_REGEX.findAll(block)
                .filterNot { it.value.contains("js-message_reply_text", ignoreCase = true) }
                .lastOrNull()
                ?: return null

            val contentStart = candidateOpen.range.last + 1
            var depth = 1
            for (tag in DIV_TAG_REGEX.findAll(block, startIndex = contentStart)) {
                val isClosing = tag.groupValues[1] == "/"
                if (isClosing) {
                    depth--
                    if (depth == 0) {
                        return block.substring(contentStart, tag.range.first)
                    }
                } else {
                    depth++
                }
            }

            // Fallback for truncated HTML snippets
            val footerIdx = block.indexOf("tgme_widget_message_footer", startIndex = contentStart)
            return if (footerIdx > contentStart) {
                block.substring(contentStart, footerIdx)
            } else {
                block.substring(contentStart)
            }
        }

        internal fun cleanHtmlToText(rawHtml: String): String {
            val withNewlines = BR_OR_P_CLOSE_REGEX.replace(rawHtml, "\n")
            val stripped = ANY_HTML_TAG_REGEX.replace(withNewlines, "")
            val decoded = decodeHtmlEntities(stripped).replace('\u00A0', ' ')

            val normalizedLines = decoded.lineSequence()
                .map { MULTI_SPACE_REGEX.replace(it, " ").trim() }
                .joinToString("\n")

            return MULTI_NEWLINE_REGEX.replace(normalizedLines, "\n\n").trim()
        }

        private fun decodeHtmlEntities(input: String): String =
            HTML_ENTITY_REGEX.replace(input) { match ->
                val dec = match.groupValues[1]
                val hex = match.groupValues[2]
                val named = match.groupValues[3]
                when {
                    dec.isNotEmpty() -> decodeCodePoint(dec.toIntOrNull(10), match.value)
                    hex.isNotEmpty() -> decodeCodePoint(hex.toIntOrNull(16), match.value)
                    else -> when (named.lowercase()) {
                        "amp" -> "&"
                        "quot" -> "\""
                        "apos" -> "'"
                        "nbsp" -> " "
                        "lt" -> "<"
                        "gt" -> ">"
                        "mdash" -> "—"
                        "ndash" -> "–"
                        "laquo" -> "«"
                        "raquo" -> "»"
                        "hellip" -> "…"
                        else -> match.value
                    }
                }
            }

        private fun decodeCodePoint(codePoint: Int?, fallback: String): String {
            if (codePoint == null || !Character.isValidCodePoint(codePoint)) return fallback
            if (codePoint == 160) return " "
            return String(Character.toChars(codePoint))
        }

        private fun parseIsoTimestampMs(raw: String): Long {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return 0L
            return try {
                OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                try {
                    Instant.parse(trimmed).toEpochMilli()
                } catch (_: DateTimeParseException) {
                    0L
                }
            }
        }

        private fun isSpamOrEmpty(text: String): Boolean {
            if (text.length < 4) return true
            val withoutHandlesAndUrls = text
                .replace(Regex("""https?://\S+"""), "")
                .replace(Regex("""@\w+"""), "")
                .trim()
            return !WORD_CHAR_REGEX.containsMatchIn(withoutHandlesAndUrls)
        }

        internal fun detectTargetType(text: String): AirTargetType {
            val norm = UkraineGazetteer.normalizeForMatch(text)
            return when {
                norm.contains("реактивн") && (
                    norm.contains("бпла") ||
                        norm.contains("шахед") ||
                        norm.contains("shahed") ||
                        norm.contains("дрон") ||
                        norm.contains("ціл")
                    ) -> AirTargetType.JET_UAV

                norm.contains("баліст") ||
                    norm.contains("швидкісн") ||
                    norm.contains("іскандер") ||
                    norm.contains("искандер") -> AirTargetType.BALLISTIC

                KAB_REGEX.containsMatchIn(norm) ||
                    norm.contains("авіабомб") ||
                    (norm.contains("керован") && norm.contains("бомб")) -> AirTargetType.KAB

                norm.contains("ракет") ||
                    norm.contains("калібр") ||
                    norm.contains("кинджал") ||
                    MISSILE_CODE_REGEX.containsMatchIn(norm) ||
                    norm.contains("циркон") ||
                    norm.contains("онікс") ||
                    norm.contains("крилат") -> AirTargetType.MISSILE

                norm.contains("розвідув") ||
                    norm.contains("розвідбпла") ||
                    norm.contains("орлан") ||
                    norm.contains("supercam") -> AirTargetType.RECON

                norm.contains("бпла") ||
                    norm.contains("шахед") ||
                    norm.contains("shahed") ||
                    norm.contains("дрон") -> AirTargetType.UAV

                else -> AirTargetType.UNKNOWN
            }
        }

        internal fun isInactiveOrSummaryPost(text: String): Boolean {
            val norm = UkraineGazetteer.normalizeForMatch(text)
            if (norm.contains("відбій")) return true
            if (CLEAR_WORD_REGEX.containsMatchIn(norm)) return true
            if (norm.contains("загроза минула") || norm.contains("небезпека минула")) return true
            if (norm.contains("усі цілі збито") || norm.contains("всі цілі збито")) return true
            if (norm.contains("локаційно втрачен")) return true
            if (norm.contains("підтверджено збиття") || norm.contains("протиповітряною обороною збито")) return true
            if (SHOT_DOWN_COUNT_REGEX.containsMatchIn(norm)) return true
            if (norm.contains("у ніч на ") || norm.contains("в ніч на ")) return true
            if (norm.contains("за минулу добу") || norm.contains("зведення повітряних сил")) return true
            if (norm.contains("всього виявлено") || norm.contains("разом до перемоги") || norm.contains("разом - до перемоги")) return true
            if (norm.length > 500) return true
            return false
        }

        private fun labelsFor(type: AirTargetType): TargetLabels = when (type) {
            AirTargetType.JET_UAV -> TargetLabels(
                uk = "Реактивний Шахед",
                en = "Jet Shahed UAV",
                ru = "Реактивный Шахед",
            )
            AirTargetType.BALLISTIC -> TargetLabels(
                uk = "Балістика",
                en = "Ballistic threat",
                ru = "Баллистика",
            )
            AirTargetType.KAB -> TargetLabels(
                uk = "КАБ",
                en = "Guided bomb (KAB)",
                ru = "КАБ",
            )
            AirTargetType.MISSILE -> TargetLabels(
                uk = "Ракета",
                en = "Missile",
                ru = "Ракета",
            )
            AirTargetType.RECON -> TargetLabels(
                uk = "Розвід. БпЛА",
                en = "Recon UAV",
                ru = "Развед. БпЛА",
            )
            AirTargetType.UAV -> TargetLabels(
                uk = "БпЛА / Шахед",
                en = "Shahed UAV",
                ru = "БпЛА / Шахед",
            )
            AirTargetType.UNKNOWN -> TargetLabels(
                uk = "Повітряна ціль",
                en = "Air target",
                ru = "Воздушная цель",
            )
        }

        private fun resolvePlacement(text: String, matches: List<GeoMatch>): Placement {
            val compassBearing = UkraineGazetteer.parseCompassBearing(text)
            if (matches.size == 1) {
                val p = matches[0].point
                return Placement(
                    mapX = p.mapX,
                    mapY = p.mapY,
                    bearingDeg = compassBearing ?: DEFAULT_BEARING_DEG,
                    placeLabel = p.nameUk,
                )
            }

            val normalized = UkraineGazetteer.normalizeForMatch(text)
            val lastIdx = matches.lastIndex
            val hasTrailingSlashCityPair =
                matches[lastIdx].point.isCity &&
                    matches[lastIdx - 1].point.isCity &&
                    isSlashBetween(normalized, matches[lastIdx - 1].end, matches[lastIdx].start)

            // Example: "БпЛА у напрямку Тальне/Звенигородка" (only the paired destination cities)
            if (matches.size == 2 && hasTrailingSlashCityPair) {
                val p0 = matches[0].point
                val p1 = matches[1].point
                return Placement(
                    mapX = (p0.mapX + p1.mapX) * 0.5f,
                    mapY = (p0.mapY + p1.mapY) * 0.5f,
                    bearingDeg = compassBearing ?: DEFAULT_BEARING_DEG,
                    placeLabel = "${p0.nameUk} / ${p1.nameUk}",
                )
            }

            val originMatch = matches.first()
            val destMatch: GeoMatch
            val destPoint: GeoPoint
            if (hasTrailingSlashCityPair) {
                val c1 = matches[lastIdx - 1].point
                val c2 = matches[lastIdx].point
                destMatch = matches[lastIdx - 1]
                destPoint = GeoPoint(
                    nameUk = "${c1.nameUk} / ${c2.nameUk}",
                    mapX = (c1.mapX + c2.mapX) * 0.5f,
                    mapY = (c1.mapY + c2.mapY) * 0.5f,
                    isCity = true,
                )
            } else {
                // Prefer specific destination city if present after the origin; otherwise last mentioned place.
                val trailingCity = matches.drop(1).lastOrNull { it.point.isCity }
                destMatch = trailingCity ?: matches.last()
                destPoint = destMatch.point
            }

            val hasTrajectory = hasTrajectoryCue(normalized, originMatch, destMatch)
            if (!hasTrajectory) {
                // Non-trajectory multi-mention (e.g. "в р-ні Умані, Черкаська область"): prefer specific city.
                val preferred = matches.firstOrNull { it.point.isCity }?.point ?: matches.first().point
                return Placement(
                    mapX = preferred.mapX,
                    mapY = preferred.mapY,
                    bearingDeg = compassBearing ?: DEFAULT_BEARING_DEG,
                    placeLabel = preferred.nameUk,
                )
            }

            val origin = originMatch.point
            val bearing = compassBearing ?: UkraineGazetteer.bearingBetween(
                origin.mapX,
                origin.mapY,
                destPoint.mapX,
                destPoint.mapY,
            )

            // When moving from an oblast to a specific destination city (or paired cities), pin right at the city.
            return if (destPoint.isCity && !origin.isCity) {
                Placement(
                    mapX = destPoint.mapX,
                    mapY = destPoint.mapY,
                    bearingDeg = bearing,
                    placeLabel = destPoint.nameUk,
                )
            } else {
                val x = origin.mapX + (destPoint.mapX - origin.mapX) * TRAJECTORY_INTERPOLATION
                val y = origin.mapY + (destPoint.mapY - origin.mapY) * TRAJECTORY_INTERPOLATION
                Placement(
                    mapX = x.coerceIn(MAP_MARGIN, UkraineGazetteer.MAP_WIDTH - MAP_MARGIN),
                    mapY = y.coerceIn(MAP_MARGIN, UkraineGazetteer.MAP_HEIGHT - MAP_MARGIN),
                    bearingDeg = bearing,
                    placeLabel = "${origin.nameUk} → ${destPoint.nameUk}",
                )
            }
        }

        private fun isSlashBetween(normalized: String, end1: Int, start2: Int): Boolean {
            if (start2 < end1 || start2 > normalized.length) return false
            return SLASH_ONLY_REGEX.matches(normalized.substring(end1, start2))
        }

        private fun hasTrajectoryCue(normalized: String, origin: GeoMatch, dest: GeoMatch): Boolean {
            val prefixStart = maxOf(0, origin.start - 16)
            val prefix = normalized.substring(prefixStart, origin.start)
            if (ORIGIN_PREFIX_REGEX.containsMatchIn(prefix)) return true

            if (dest.start > origin.end) {
                val between = normalized.substring(origin.end, dest.start)
                if (TRAJECTORY_BETWEEN_REGEX.containsMatchIn(between)) return true
            }
            return false
        }

        private fun applyDeterministicJitter(
            x: Float,
            y: Float,
            placed: List<Pair<Float, Float>>,
        ): Pair<Float, Float> {
            fun collides(cx: Float, cy: Float): Boolean =
                placed.any { (px, py) -> hypot((cx - px).toDouble(), (cy - py).toDouble()) < COLLISION_THRESHOLD_PX }

            if (!collides(x, y)) return x to y

            for (slot in 1..24) {
                val ring = (slot - 1) / 6
                val radius = 12.0 + ring * 9.0
                val angleRad = ((slot - 1) * 60.0 + 30.0) * PI / 180.0
                val candidateX = (x + radius * cos(angleRad))
                    .toFloat()
                    .coerceIn(MAP_MARGIN, UkraineGazetteer.MAP_WIDTH - MAP_MARGIN)
                val candidateY = (y + radius * sin(angleRad))
                    .toFloat()
                    .coerceIn(MAP_MARGIN, UkraineGazetteer.MAP_HEIGHT - MAP_MARGIN)
                if (!collides(candidateX, candidateY)) {
                    return candidateX to candidateY
                }
            }
            return x to y
        }
    }
}
