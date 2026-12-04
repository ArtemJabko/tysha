package ua.rienquunreve.tysha.domain.stats

import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.DailyAlertMinutes
import ua.rienquunreve.tysha.domain.model.SleepAlertStats
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object AlertStatsCalculator {
    const val DEFAULT_NIGHT_START_HOUR = 23
    const val DEFAULT_NIGHT_END_HOUR = 7

    val KYIV_ZONE: ZoneId = runCatching { ZoneId.of("Europe/Kyiv") }
        .getOrElse { ZoneId.of("Europe/Kiev") }

    private const val MILLIS_PER_MINUTE = 60_000L
    private val DAY_LABEL_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM")

    fun nightOverlapMinutes(
        startMs: Long,
        endMs: Long,
        zone: ZoneId = KYIV_ZONE,
        nightStartHour: Int = DEFAULT_NIGHT_START_HOUR,
        nightEndHour: Int = DEFAULT_NIGHT_END_HOUR
    ): Int {
        val overlapMs = nightOverlapMillis(
            startMs = startMs,
            endMs = endMs,
            zone = zone,
            nightStartHour = nightStartHour,
            nightEndHour = nightEndHour
        )
        return (overlapMs / MILLIS_PER_MINUTE).toInt()
    }

    fun isQuietNightNow(
        nowMs: Long,
        nightStartHour: Int = DEFAULT_NIGHT_START_HOUR,
        nightEndHour: Int = DEFAULT_NIGHT_END_HOUR,
        zone: ZoneId = KYIV_ZONE
    ): Boolean {
        val startHour = nightStartHour.coerceIn(0, 23)
        val endHour = nightEndHour.coerceIn(0, 23)
        if (startHour == endHour) return false
        val currentHour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        return if (startHour > endHour) {
            currentHour >= startHour || currentHour < endHour
        } else {
            currentHour in startHour until endHour
        }
    }

    fun computeStats(
        events: List<AlertHistoryEvent>,
        days: Int,
        nowMs: Long,
        zone: ZoneId = KYIV_ZONE,
        nightStartHour: Int = DEFAULT_NIGHT_START_HOUR,
        nightEndHour: Int = DEFAULT_NIGHT_END_HOUR
    ): SleepAlertStats {
        val safeDays = days.coerceAtLeast(1)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val firstDate = today.minusDays((safeDays - 1).toLong())
        val windowStartMs = firstDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val windowEndMs = nowMs

        val clippedIntervals = mutableListOf<Pair<Long, Long>>()
        var alertCount = 0
        var longestMinutes = 0

        for (event in events) {
            val rawStart = event.startedAtMs
            val rawEnd = event.endedAtMs ?: nowMs
            if (rawEnd <= rawStart) continue

            val clippedStart = maxOf(rawStart, windowStartMs)
            val clippedEnd = minOf(rawEnd, windowEndMs)
            if (clippedEnd <= clippedStart) continue

            alertCount += 1
            val durationMin = ((clippedEnd - clippedStart) / MILLIS_PER_MINUTE).toInt()
            if (durationMin > longestMinutes) {
                longestMinutes = durationMin
            }
            clippedIntervals += clippedStart to clippedEnd
        }

        val merged = mergeIntervals(clippedIntervals)

        val totalMs = merged.sumOf { (s, e) -> e - s }
        val nightMs = merged.sumOf { (s, e) ->
            nightOverlapMillis(
                startMs = s,
                endMs = e,
                zone = zone,
                nightStartHour = nightStartHour,
                nightEndHour = nightEndHour
            )
        }

        val dailyList = ArrayList<DailyAlertMinutes>(safeDays)
        for (offset in 0 until safeDays) {
            val date = firstDate.plusDays(offset.toLong())
            val dayStartMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val nextDayStartMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEndMs = minOf(windowEndMs, nextDayStartMs)

            var dayTotalMs = 0L
            var dayNightMs = 0L
            if (dayEndMs > dayStartMs) {
                for ((intervalStart, intervalEnd) in merged) {
                    if (intervalEnd <= dayStartMs) continue
                    if (intervalStart >= dayEndMs) break
                    val overlapStart = maxOf(intervalStart, dayStartMs)
                    val overlapEnd = minOf(intervalEnd, dayEndMs)
                    if (overlapEnd > overlapStart) {
                        dayTotalMs += (overlapEnd - overlapStart)
                        dayNightMs += nightOverlapMillis(
                            startMs = overlapStart,
                            endMs = overlapEnd,
                            zone = zone,
                            nightStartHour = nightStartHour,
                            nightEndHour = nightEndHour
                        )
                    }
                }
            }

            dailyList += DailyAlertMinutes(
                dateIso = date.toString(),
                dayLabel = date.format(DAY_LABEL_FORMATTER),
                totalMinutes = (dayTotalMs / MILLIS_PER_MINUTE).toInt(),
                nightMinutes = (dayNightMs / MILLIS_PER_MINUTE).toInt()
            )
        }

        return SleepAlertStats(
            totalAlertMinutes = (totalMs / MILLIS_PER_MINUTE).toInt(),
            nightAlertMinutes = (nightMs / MILLIS_PER_MINUTE).toInt(),
            alertCount = alertCount,
            longestMinutes = longestMinutes,
            dailyMinutes = dailyList
        )
    }

    internal fun nightOverlapMillis(
        startMs: Long,
        endMs: Long,
        zone: ZoneId = KYIV_ZONE,
        nightStartHour: Int = DEFAULT_NIGHT_START_HOUR,
        nightEndHour: Int = DEFAULT_NIGHT_END_HOUR
    ): Long {
        if (endMs <= startMs) return 0L
        val safeStartHour = nightStartHour.coerceIn(0, 23)
        val safeEndHour = nightEndHour.coerceIn(0, 23)
        if (safeStartHour == safeEndHour) return 0L

        val startDate = Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate()
        val endDate = Instant.ofEpochMilli(endMs).atZone(zone).toLocalDate()
        val wrapsMidnight = safeStartHour > safeEndHour
        val firstWindowDate = if (wrapsMidnight) startDate.minusDays(1) else startDate

        var totalOverlapMs = 0L
        var currentDate = firstWindowDate
        while (!currentDate.isAfter(endDate)) {
            val windowStart = ZonedDateTime.of(
                currentDate,
                LocalTime.of(safeStartHour, 0),
                zone
            ).toInstant().toEpochMilli()

            val windowEndDate = if (wrapsMidnight) currentDate.plusDays(1) else currentDate
            val windowEnd = ZonedDateTime.of(
                windowEndDate,
                LocalTime.of(safeEndHour, 0),
                zone
            ).toInstant().toEpochMilli()

            if (windowEnd > windowStart) {
                val overlapStart = maxOf(startMs, windowStart)
                val overlapEnd = minOf(endMs, windowEnd)
                if (overlapEnd > overlapStart) {
                    totalOverlapMs += (overlapEnd - overlapStart)
                }
            }
            currentDate = currentDate.plusDays(1)
        }
        return totalOverlapMs
    }

    private fun mergeIntervals(intervals: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        if (intervals.size <= 1) return intervals
        val sorted = intervals.sortedBy { it.first }
        val merged = ArrayList<Pair<Long, Long>>(sorted.size)
        var currentStart = sorted[0].first
        var currentEnd = sorted[0].second
        for (i in 1 until sorted.size) {
            val (nextStart, nextEnd) = sorted[i]
            if (nextStart <= currentEnd) {
                currentEnd = maxOf(currentEnd, nextEnd)
            } else {
                merged += currentStart to currentEnd
                currentStart = nextStart
                currentEnd = nextEnd
            }
        }
        merged += currentStart to currentEnd
        return merged
    }
}
