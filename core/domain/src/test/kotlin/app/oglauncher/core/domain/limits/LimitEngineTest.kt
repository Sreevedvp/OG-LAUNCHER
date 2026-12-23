package app.oglauncher.core.domain.limits

import app.oglauncher.core.domain.Cases
import app.oglauncher.core.domain.Cases.items
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LimitEngineTest {
    @Test
    fun `every case in the file`() = Cases.check("limits.csv", 9) { row ->
        val days = if (row[3] == "all") DayOfWeek.entries.toSet() else row[3].items().map(DayOfWeek::valueOf).toSet()
        val rule = LimitRule(7, row[1].takeUnless { it == "*" }, row[2].toInt(), days, block = true)
        val used = row[5].items().associate { it.substringBefore(':') to it.substringAfter(':').toLong() * 60_000 }
        val status = LimitEngine.check(listOf(rule), DayOfWeek.valueOf(row[4]), used, mapOf(7L to row[6].toInt())).singleOrNull()
        assertEquals(row[7], status?.stage?.name ?: "NONE")
        assertEquals(row[8].toLong(), (status?.leftMs ?: 0) / 60_000)
    }

    @Test
    fun `waiting for the next stage lands exactly on it`() {
        val rule = LimitRule(1, "a", 10, DayOfWeek.entries.toSet(), block = true)
        var used = 0L
        val stages = ArrayList<LimitStage>()
        while (true) {
            val status = LimitEngine.check(listOf(rule), DayOfWeek.MONDAY, mapOf("a" to used)).single()
            stages += status.stage
            used += status.untilNextStageMs ?: break
        }
        assertEquals(listOf(LimitStage.CLEAR, LimitStage.WARN, LimitStage.REACHED), stages)
        assertEquals(600_000L, used)
    }

    @Test
    fun `an app's own limit is named before the whole phone's`() {
        val all = DayOfWeek.entries.toSet()
        val statuses = LimitEngine.check(listOf(LimitRule(1, null, 1, all, true), LimitRule(2, "a", 1, all, true)), DayOfWeek.MONDAY, mapOf("a" to 60_000L))
        assertEquals(2L, LimitEngine.blocking(statuses, "a")?.rule?.id)
        assertEquals(1L, LimitEngine.blocking(statuses, "b")?.rule?.id)
        assertNull(LimitEngine.blocking(emptyList(), "a"))
    }
}
