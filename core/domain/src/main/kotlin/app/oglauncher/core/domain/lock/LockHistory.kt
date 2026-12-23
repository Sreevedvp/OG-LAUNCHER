package app.oglauncher.core.domain.lock

import java.time.LocalDate

enum class LockResult { COMPLETED, ENDED_EARLY }

data class PastLock(val date: LocalDate, val minutes: Int, val result: LockResult)

data class LockSummary(val completed: Int, val minutes: Int, val streakDays: Int)

object LockHistory {
    /** The streak counts days in a row with a completed lock. Today may still be to come. */
    fun summarise(locks: List<PastLock>, today: LocalDate): LockSummary {
        val done = locks.filter { it.result == LockResult.COMPLETED }
        val days = done.mapTo(HashSet()) { it.date }
        val from = if (today in days) today else today.minusDays(1)
        val streak = generateSequence(from) { it.minusDays(1) }.takeWhile { it in days }.count()
        return LockSummary(done.size, done.sumOf { it.minutes }, streak)
    }
}
