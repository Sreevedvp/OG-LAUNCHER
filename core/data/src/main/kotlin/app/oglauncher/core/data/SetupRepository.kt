package app.oglauncher.core.data

import app.oglauncher.core.data.db.IngestState
import app.oglauncher.core.data.db.IngestStateDao
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Phase 0 check that writing to and reading from the database works. Replaced in phase 1. */
class SetupRepository @Inject constructor(private val dao: IngestStateDao) {
    val lastCheckAt: Flow<Long?> = dao.observe(SOURCE).map { it?.lastRunAt }

    suspend fun recordCheck(now: Long) {
        dao.save(IngestState(source = SOURCE, lastEventAt = now, lastRunAt = now))
    }

    private companion object {
        const val SOURCE = "setup_check"
    }
}
