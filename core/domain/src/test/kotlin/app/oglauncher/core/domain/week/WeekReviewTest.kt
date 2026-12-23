package app.oglauncher.core.domain.week

import app.oglauncher.core.domain.Cases
import app.oglauncher.core.domain.Cases.items
import app.oglauncher.core.domain.usage.AppUsage
import app.oglauncher.core.domain.usage.DayUsage
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekReviewTest {
    private val end = LocalDate.parse("2026-12-21")

    @Test
    fun `alerts for every week in the file`() = Cases.check("weekly.csv", 7) { row ->
        val (unlocks, unlocksBefore) = row[3].items().map { it.toInt() }
        val (done, broken) = row[5].items().map { it.toInt() }
        val days = days(row[2], end.minusDays(7), unlocksBefore, 0) + days(row[1], end, unlocks, row[4].toInt())
        val locks = List(done) { lock(true) } + List(broken) { lock(false) }
        val review = WeekReview.of(days, locks, end)
        assertEquals(row[6].items(), review.alerts.map(::describe))
        assertEquals(done * 25, review.focusMinutes)
    }

    @Test
    fun `when the review is sent`() = Cases.check("weekly_due.csv", 4) { (_, now, sent, expected) ->
        assertEquals(expected.ifEmpty { null }?.let(LocalDate::parse), WeekReview.due(LocalDateTime.parse(now), sent.ifEmpty { null }?.let(LocalDate::parse)))
    }

    private fun days(spec: String, before: LocalDate, unlocks: Int, night: Int): List<DayUsage> {
        val (count, minutes) = spec.split('x').map { it.toInt() }
        val hours = List(24) { if (it == 23) night * 60_000L else 0L }
        return List(count) { DayUsage(before.minusDays(it + 1L), minutes * 60_000L, hours, listOf(AppUsage("app", minutes * 60_000L, 1, 0)), unlocks) }
    }

    private fun lock(done: Boolean) = LockRecord(end.minusDays(1).atTime(10, 0), end.minusDays(1), 25, done, 0)

    private fun describe(alert: WeekAlert) = when (alert) {
        is WeekAlert.ScreenTime -> "time:${alert.percent}"
        is WeekAlert.AppRising -> "app:${alert.extra / 60_000}"
        is WeekAlert.Unlocks -> "unlocks:${alert.average}"
        is WeekAlert.LateNights -> "night:${alert.average / 60_000}"
        is WeekAlert.LocksBroken -> "locks:${alert.count}"
    }
}
