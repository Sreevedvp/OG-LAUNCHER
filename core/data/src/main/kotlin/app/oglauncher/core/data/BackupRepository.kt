package app.oglauncher.core.data

import app.oglauncher.core.data.db.BackupDao
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BackupRepository @Inject constructor(
    private val dao: BackupDao,
    private val settings: SettingsRepository,
    private val locks: LockRepository,
    private val usage: UsageRepository,
) {
    suspend fun save(out: OutputStream) = withContext(Dispatchers.IO) {
        usage.refresh()
        BackupFile.write(out, dao.read(), settings.portable())
    }

    suspend fun saveCsv(out: OutputStream) = withContext(Dispatchers.IO) {
        usage.refresh()
        BackupFile.writeCsv(out, dao.read())
    }

    /** Replaces what is here. Throws [NotABackup], with nothing changed, if the file is no good. */
    suspend fun restore(input: InputStream) = withContext(Dispatchers.IO) {
        val (everything, options) = BackupFile.read(input)
        // Otherwise a backup would be a way out of a lock.
        if (locks.isRunning()) throw LockedNow()
        usage.pausingImports { dao.replace(everything, System.currentTimeMillis()) }
        settings.restore(options)
    }
}

class LockedNow : Exception()
