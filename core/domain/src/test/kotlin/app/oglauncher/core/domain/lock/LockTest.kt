package app.oglauncher.core.domain.lock

import app.oglauncher.core.domain.Cases
import app.oglauncher.core.domain.Cases.items
import app.oglauncher.core.domain.limits.LimitEngine
import app.oglauncher.core.domain.limits.LimitRule
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L

class LockTimerTest {
    @Test
    fun `every case in the file`() = Cases.check("lock_timer.csv", 9) { row ->
        val n = row.drop(1).map { it.toLong() }
        val timer = LockTimer(n[0] * MINUTE, Clocks(n[1] * MINUTE, n[2] * MINUTE, n[3].toInt()))
        assertEquals(n[7] * MINUTE, timer.remainingAt(Clocks(n[4] * MINUTE, n[5] * MINUTE, n[6].toInt())))
    }

    @Test
    fun `saving often changes nothing`() {
        val start = Clocks(1_000_000, 5_000, 1)
        var timer = LockTimer.start(30 * MINUTE, start)
        repeat(20) { step -> timer = timer.save(Clocks(start.wall + step * 7_919, start.elapsed + (step + 1) * MINUTE, 1)) }
        assertEquals(10 * MINUTE, timer.remaining)
    }

    @Test
    fun `length is kept within bounds and nonsense is not believed`() {
        val now = Clocks(1, 1, 1)
        assertEquals(LockTimer.MIN_MS, LockTimer.start(1, now).remaining)
        assertEquals(LockTimer.MAX_MS, LockTimer.start(Long.MAX_VALUE, now).remaining)
        assertNull(LockTimer.restore(LockTimer.MAX_MS + 1, now))
        assertNull(LockTimer.restore(-5, now))
        assertNull(LockTimer.restore(1_000, Clocks(0, 0, 1)))
    }

    @Test
    fun `early exit needs a full minute in one go`() {
        val asked = Clocks(0, 10_000, 3)
        assertEquals(EarlyExit.WAIT_MS, EarlyExit.waitLeft(asked, asked))
        assertEquals(0, EarlyExit.waitLeft(asked, Clocks(0, 70_000, 3)))
        assertEquals(EarlyExit.WAIT_MS, EarlyExit.waitLeft(asked, Clocks(999_999, 70_000, 4)))
    }
}

class GuardTest {
    private val people = setOf("chat", "video", "music", "dialer", "settings", "clock", "maps")
    private val always = setOf("dialer", "settings", "clock", "home")

    @Test
    fun `every case in the file`() = Cases.check("guard.csv", 6) { (_, screen, allows, call, limit, expected) ->
        val statuses = limit.items().flatMap { text ->
            val (app, amount, action) = text.split(':')
            val (used, minutes) = amount.split('/').map { it.toInt() }
            val rule = LimitRule(1, app.takeUnless { it == "*" }, minutes, DayOfWeek.entries.toSet(), action == "block")
            LimitEngine.check(listOf(rule), DayOfWeek.MONDAY, mapOf((rule.packageName ?: "any") to used * MINUTE))
        }
        val guard = Guard(people, always, if (allows == "-") null else allows.items().toSet(), statuses, call == "yes")
        val answer = when (val verdict = guard.judge(screen.items())) {
            Verdict.Allow -> "ALLOW"
            is Verdict.StoppedByLock -> "LOCK ${verdict.packageName}"
            is Verdict.StoppedByLimit -> "LIMIT ${verdict.packageName}"
        }
        assertEquals(expected, answer)
    }

    /** Whatever anyone adds to the rules later, the way out must stay open. */
    @Test
    fun `nothing can ever stop the phone, settings, alarms or home`() {
        val block = LimitRule(1, null, 1, DayOfWeek.entries.toSet(), block = true)
        val over = LimitEngine.check(listOf(block), DayOfWeek.MONDAY, mapOf("x" to 999 * MINUTE))
        always.forEach { app ->
            listOf(null, emptySet(), setOf("music")).forEach { allows ->
                assertEquals(Verdict.Allow, Guard(people + "home", always, allows, over, inCall = false).judge(listOf(app)))
            }
        }
    }
}

class LockHistoryTest {
    @Test
    fun `every case in the file`() = Cases.check("streaks.csv", 6) { (_, today, locks, completed, minutes, streak) ->
        val past = locks.items().map {
            val (date, length, how) = it.split(':')
            PastLock(LocalDate.parse(date), length.toInt(), if (how == "done") LockResult.COMPLETED else LockResult.ENDED_EARLY)
        }
        assertEquals(LockSummary(completed.toInt(), minutes.toInt(), streak.toInt()), LockHistory.summarise(past, LocalDate.parse(today)))
        assertTrue(past.size >= completed.toInt())
    }
}

private operator fun <T> List<T>.component6(): T = this[5]
