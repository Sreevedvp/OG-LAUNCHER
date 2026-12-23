package app.oglauncher.core.data

import app.oglauncher.core.data.db.AppDao
import app.oglauncher.core.data.db.IngestState
import app.oglauncher.core.data.db.UnlockRow
import app.oglauncher.core.data.db.UsageDao
import app.oglauncher.core.data.db.UsageSessionRow
import app.oglauncher.core.domain.usage.AppSession
import app.oglauncher.core.domain.usage.DayUsage
import app.oglauncher.core.domain.usage.SessionBuilder
import app.oglauncher.core.domain.usage.UsageSummary
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Copies usage into our own database, because Android forgets the details after a few days. */
@Singleton
class UsageRepository @Inject constructor(private val dao: UsageDao, private val apps: AppDao, private val reader: UsageReader) {
    private val lock = Mutex()
    private val openNow = MutableStateFlow<List<AppSession>>(emptyList())

    val firstRecordedAt: Flow<Long?> = dao.observeState().map { it?.firstRunAt }

    fun isAllowed() = reader.isAllowed()

    /** Returns false if Android would not give us data. Safe to call at any time. */
    suspend fun refresh(now: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val state = dao.state()
            // If the clock was set back, start again from now rather than reading the future.
            val from = (state?.resumeFrom ?: (now - FIRST_LOOK_BACK)).coerceAtMost(now)
            val raw = reader.read(from, now) ?: return@withLock false
            val result = SessionBuilder.build(raw.events, now)
            dao.replaceFrom(
                from,
                result.sessions.map { UsageSessionRow(it.packageName, it.start, it.end) },
                raw.unlocks.map(::UnlockRow),
                IngestState("usage", result.resumeFrom, state?.firstRunAt ?: now),
            )
            openNow.value = SessionBuilder.stillOpen(raw.events.filter { it.at >= result.resumeFrom }, now)
            true
        }
    }

    /** Deletes the recorded history. Recording goes on from now; Android's own older data is not read again. */
    suspend fun forgetAll(now: Long = System.currentTimeMillis()) = lock.withLock {
        dao.forgetAll(LocalDate.now().toString(), IngestState("usage", now, now))
        openNow.value = emptyList()
    }

    /** Nothing is imported while [change] replaces the tables. */
    internal suspend fun pausingImports(change: suspend () -> Unit) = lock.withLock {
        change()
        openNow.value = emptyList()
    }

    /** Deletes what ended before [date]. */
    suspend fun prune(date: LocalDate) = lock.withLock {
        dao.prune(date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), date.toString())
    }

    /** One entry per day, oldest first. */
    fun days(from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault(), only: String? = null): Flow<List<DayUsage>> {
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val known = apps.observeKnownPackages().map { it.toSet() }.distinctUntilChanged()
        return combine(dao.sessions(start, end), dao.unlocks(start, end), openNow, known) { rows, unlocks, open, names ->
            // Only real apps: other home screens and system dialogs are not "using an app".
            val sessions = (rows.map { AppSession(it.packageName, it.startAt, it.endAt) } + open).filter { it.packageName in names && (only == null || it.packageName == only) }
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }
                .map { UsageSummary.day(it, zone, sessions, unlocks) }.toList()
        }.flowOn(Dispatchers.Default)
    }

    private companion object {
        /** Android keeps "a few days"; asking for more is harmless. */
        const val FIRST_LOOK_BACK = 10L * 24 * 60 * 60 * 1000
    }
}
