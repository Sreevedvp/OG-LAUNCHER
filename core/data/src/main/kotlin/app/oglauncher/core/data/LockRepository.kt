package app.oglauncher.core.data

import app.oglauncher.core.data.db.LockAllowedRow
import app.oglauncher.core.data.db.LockDao
import app.oglauncher.core.data.db.LockRow
import app.oglauncher.core.data.db.SavedClocks
import app.oglauncher.core.domain.lock.Clocks
import app.oglauncher.core.domain.lock.LockHistory
import app.oglauncher.core.domain.lock.LockResult
import app.oglauncher.core.domain.lock.LockSummary
import app.oglauncher.core.domain.lock.LockTimer
import app.oglauncher.core.domain.lock.PastLock
import app.oglauncher.core.domain.week.LockRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class RunningLock(
    val id: Long,
    val durationMs: Long,
    val timer: LockTimer,
    val exitAsked: Clocks?,
    val attempts: Int,
    val allowed: Set<String>,
)

@Singleton
class LockRepository @Inject constructor(private val dao: LockDao, private val clock: PhoneClock) {

    val allowed: Flow<Set<String>> = dao.observeAllowed().map { it.toSet() }

    /** Null when nothing is locked. Damaged data also gives null: better unlocked than stuck. */
    val running: Flow<RunningLock?> = combine(dao.observeRunning(), allowed) { row, apps ->
        row?.let { lock ->
            LockTimer.restore(lock.remainingMs, lock.saved.toClocks())?.takeIf { it.remainingAt(clock.now()) > 0 }?.let {
                RunningLock(lock.id, lock.durationMs, it, lock.exitAsked?.toClocks(), lock.attempts, apps)
            }
        }
    }

    /** Every lock that is over, newest first. */
    val past: Flow<List<LockRecord>> = dao.observePast().map { rows ->
        val zone = ZoneId.systemDefault()
        fun Long.local() = Instant.ofEpochMilli(this).atZone(zone).toLocalDateTime()
        rows.map { LockRecord(it.startedAt.local(), (it.endedAt ?: it.startedAt).local().toLocalDate(), (it.durationMs / 60_000).toInt(), it.completed, it.attempts) }
    }

    val summary: Flow<LockSummary> = dao.observePast().map { rows ->
        val zone = ZoneId.systemDefault()
        LockHistory.summarise(
            rows.map {
                PastLock(
                    Instant.ofEpochMilli(it.endedAt ?: it.startedAt).atZone(zone).toLocalDate(),
                    (it.durationMs / 60_000).toInt(),
                    if (it.completed) LockResult.COMPLETED else LockResult.ENDED_EARLY,
                )
            },
            LocalDate.now(zone),
        )
    }

    suspend fun setAllowed(packageName: String, allowed: Boolean) =
        if (allowed) dao.allow(LockAllowedRow(packageName)) else dao.disallow(packageName)

    suspend fun start(durationMs: Long) {
        // Whatever was still open belongs to the past.
        dao.running()?.let { dao.end(it.id, System.currentTimeMillis(), completed = false) }
        val now = clock.now()
        val timer = LockTimer.start(durationMs, now)
        dao.save(LockRow(startedAt = now.wall, durationMs = timer.remaining, remainingMs = timer.remaining, saved = now.toRow()))
    }

    /** Saves the time left and closes a lock that is over. Returns true if one was just completed. */
    suspend fun checkpoint(): Boolean {
        val row = dao.running() ?: return false
        val now = clock.now()
        val timer = LockTimer.restore(row.remainingMs, row.saved.toClocks())
        if (timer == null) {
            dao.end(row.id, now.wall, completed = false)
            return false
        }
        val saved = timer.save(now)
        if (saved.remaining == 0L) {
            dao.end(row.id, now.wall, completed = true)
            return true
        }
        dao.save(row.copy(remainingMs = saved.remaining, saved = now.toRow()))
        return false
    }

    suspend fun askToExit() = change { it.copy(exitAsked = clock.now().toRow()) }
    suspend fun stay() = change { it.copy(exitAsked = null) }
    suspend fun endEarly() {
        dao.running()?.let { dao.end(it.id, System.currentTimeMillis(), completed = false) }
    }

    suspend fun countAttempt(id: Long) = dao.countAttempt(id)
    suspend fun isRunning(): Boolean = running.first() != null

    private suspend fun change(edit: (LockRow) -> LockRow) {
        dao.running()?.let { dao.save(edit(it)) }
    }

    private fun SavedClocks.toClocks() = Clocks(wall, elapsed, boot)
    private fun Clocks.toRow() = SavedClocks(wall, elapsed, boot)
}
