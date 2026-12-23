package app.oglauncher.core.domain.week

import app.oglauncher.core.domain.usage.DayUsage
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** A lock that is over. [date] is the day it ended. */
data class LockRecord(val startedAt: LocalDateTime, val date: LocalDate, val minutes: Int, val completed: Boolean, val attempts: Int)

sealed interface WeekAlert {
    data class ScreenTime(val percent: Int, val average: Long, val before: Long) : WeekAlert
    data class AppRising(val packageName: String, val extra: Long) : WeekAlert
    data class Unlocks(val average: Int, val before: Int) : WeekAlert
    data class LateNights(val average: Long) : WeekAlert
    data class LocksBroken(val count: Int) : WeekAlert
}

/** What stood out in seven full days, compared with the seven before. */
data class WeekReview(
    val knownDays: Int,
    val average: Long,
    /** Null when the week before is not known well enough to compare. */
    val changePercent: Int?,
    val focusMinutes: Int,
    val locksDone: Int,
    val alerts: List<WeekAlert>,
) {
    val isKnown get() = knownDays >= ENOUGH_DAYS

    companion object {
        const val ENOUGH_DAYS = 3
        private const val MINUTE = 60_000L
        private val NIGHT = listOf(23, 0, 1, 2, 3, 4)

        /** Covers the seven days before [end]. [days] holds only days we really recorded: unknown is not zero. */
        fun of(days: List<DayUsage>, locks: List<LockRecord>, end: LocalDate): WeekReview {
            val now = days.filter { it.date >= end.minusDays(7) && it.date < end }
            val before = days.filter { it.date >= end.minusDays(14) && it.date < end.minusDays(7) }
            val lately = locks.filter { it.date >= end.minusDays(7) && it.date < end }
            val done = lately.filter { it.completed }

            val average = now.mean { it.millis }
            val averageBefore = before.mean { it.millis }
            val comparable = now.size >= ENOUGH_DAYS && before.size >= ENOUGH_DAYS
            val change = if (comparable && averageBefore >= 10 * MINUTE) ((average - averageBefore) * 100.0 / averageBefore).roundToInt() else null

            val alerts = buildList {
                if (change != null && (change >= 15 || change <= -15)) add(WeekAlert.ScreenTime(change, average, averageBefore))
                if (comparable) {
                    val apps = now.perApp()
                    val appsBefore = before.perApp()
                    apps.map { (name, total) -> name to total / now.size - (appsBefore[name] ?: 0) / before.size }
                        .maxByOrNull { it.second }?.takeIf { it.second >= 15 * MINUTE }?.let { add(WeekAlert.AppRising(it.first, it.second)) }
                    val unlocks = now.mean { it.unlocks.toLong() }.toInt()
                    val unlocksBefore = before.mean { it.unlocks.toLong() }.toInt()
                    if (unlocks >= unlocksBefore + 10 && unlocks * 100 >= unlocksBefore * 120) add(WeekAlert.Unlocks(unlocks, unlocksBefore))
                }
                if (now.size >= ENOUGH_DAYS) {
                    val night = now.mean { day -> NIGHT.sumOf { day.hours.getOrElse(it) { 0L } } }
                    if (night >= 20 * MINUTE) add(WeekAlert.LateNights(night))
                }
                val broken = lately.size - done.size
                if (broken >= 2 && broken >= done.size) add(WeekAlert.LocksBroken(broken))
            }
            return WeekReview(now.size, average, change, done.sumOf { it.minutes }, done.size, alerts)
        }

        /**
         * The Monday whose review should be sent now, or null. It goes out on Monday, or on Tuesday if the
         * phone was off, during the day, and once.
         */
        fun due(now: LocalDateTime, lastSent: LocalDate?): LocalDate? {
            if (now.hour !in 9..20 || now.dayOfWeek > DayOfWeek.TUESDAY) return null
            val monday = now.toLocalDate().with(DayOfWeek.MONDAY)
            return monday.takeIf { lastSent == null || lastSent < monday }
        }

        private fun List<DayUsage>.mean(value: (DayUsage) -> Long): Long = if (isEmpty()) 0 else sumOf(value) / size
        private fun List<DayUsage>.perApp() = flatMap { it.apps }.groupBy({ it.packageName }, { it.millis }).mapValues { it.value.sum() }
    }
}

/** Days before recording began are unknown, not zero. */
fun List<DayUsage>.recordedSince(since: LocalDate?) = filter { it.millis > 0 || (since != null && it.date >= since) }
