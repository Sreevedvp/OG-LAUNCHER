package app.oglauncher.core.domain.usage

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeriodUsageTest {
    private val first = LocalDate.parse("2026-12-01")

    private fun day(offset: Long, vararg minutes: Pair<String, Int>): DayUsage {
        val apps = minutes.map { (name, count) -> AppUsage(name, count * 60_000L, 2, count * 30_000L) }
        return DayUsage(first.plusDays(offset), apps.sumOf { it.millis }, List(24) { if (it == 9) apps.sumOf { app -> app.millis } else 0 }, apps, 10)
    }

    @Test
    fun `days are added up per app`() {
        val period = PeriodUsage.of(listOf(day(0, "chat" to 30, "map" to 10), day(1, "chat" to 60), day(2, "map" to 20)))
        assertEquals(120 * 60_000L, period.total)
        assertEquals(40 * 60_000L, period.average)
        assertEquals(listOf("chat" to 90, "map" to 30), period.apps.map { it.packageName to (it.millis / 60_000).toInt() })
        assertEquals(period.total, period.apps.sumOf { it.millis })
        assertEquals(30, period.unlocks)
        assertEquals(8, period.opens)
        assertEquals(30 * 60_000L, period.longest)
        assertEquals(first.plusDays(1), period.busiest)
        assertEquals(first.plusDays(2), period.quietest)
        assertEquals(period.average, period.hours.sum())
    }

    @Test
    fun `today is not over, so it does not drag the average down`() {
        val days = listOf(day(0, "chat" to 60), day(1, "chat" to 40), day(2, "chat" to 1))
        val period = PeriodUsage.of(days, unfinished = first.plusDays(2))
        assertEquals(50 * 60_000L, period.average)
        assertEquals(first.plusDays(1), period.quietest)
        assertEquals(101 * 60_000L, period.total)
        assertEquals(60_000L, PeriodUsage.of(days.takeLast(1), unfinished = first.plusDays(2)).average)
    }

    @Test
    fun `nothing recorded gives zeros`() {
        val period = PeriodUsage.of(emptyList())
        assertEquals(0, period.average)
        assertNull(period.busiest)
    }
}
