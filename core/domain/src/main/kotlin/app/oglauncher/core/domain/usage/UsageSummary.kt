package app.oglauncher.core.domain.usage

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class AppUsage(val packageName: String, val millis: Long, val opens: Int, val longest: Long)

data class DayUsage(
    val date: LocalDate,
    val millis: Long,
    val hours: List<Long>,
    val apps: List<AppUsage>,
    val unlocks: Int,
)

/** Adds sessions up by day and hour. Sessions crossing midnight count towards both days. */
object UsageSummary {
    fun day(date: LocalDate, zone: ZoneId, sessions: List<AppSession>, unlocks: List<Long>): DayUsage {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val inside = sessions.filter { it.end > start && it.start < end }
        val hours = LongArray(24)
        inside.forEach { session ->
            var from = maxOf(session.start, start)
            val until = minOf(session.end, end)
            while (from < until) {
                val local = Instant.ofEpochMilli(from).atZone(zone)
                val next = local.toLocalDate().atTime(local.hour, 0).atZone(zone).toInstant().toEpochMilli().let {
                    // Guard against clock changes that make an hour repeat.
                    if (it + HOUR > from) it + HOUR else from + HOUR
                }
                hours[local.hour] += minOf(next, until) - from
                from = next
            }
        }
        val apps = inside.groupBy { it.packageName }.map { (name, list) ->
            AppUsage(
                packageName = name,
                millis = list.sumOf { minOf(it.end, end) - maxOf(it.start, start) },
                opens = list.count { it.start >= start },
                longest = list.maxOf { minOf(it.end, end) - maxOf(it.start, start) },
            )
        }.sortedByDescending { it.millis }
        return DayUsage(date, apps.sumOf { it.millis }, hours.toList(), apps, unlocks.count { it in start until end })
    }

    /** "2h 5m", "48m", "<1m" or "0m". */
    fun duration(millis: Long): String {
        val minutes = millis / 60_000
        return when {
            minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
            minutes == 0L && millis > 0 -> "<1m"
            else -> "${minutes}m"
        }
    }

    private const val HOUR = 3_600_000L
}

/** Screen time up to [hour]:[minute] on that day, for a fair comparison with today so far. */
fun DayUsage.by(hour: Int, minute: Int): Long = hours.take(hour).sum() + (hours.getOrNull(hour) ?: 0) * minute / 60
