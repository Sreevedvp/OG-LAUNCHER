package app.oglauncher.core.data

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import java.io.File

/**
 * Lets the launcher start again after its database file was damaged. The damaged file is kept as a copy.
 * Marks are plain files, because nothing else can be trusted at that moment.
 */
object DataCare {
    internal const val DATABASE = "og.db"
    private val parts = listOf("", "-wal", "-shm")

    /** SQLite's words for error 11 (corrupt) and 26 (not a database). */
    private val damage = Regex("malformed|not a database|error code: (11|26)\\b", RegexOption.IGNORE_CASE)

    fun isDamage(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.take(10).any { it.javaClass.name.contains("SQL") && damage.containsMatchIn(it.message.orEmpty()) }

    /** The next start of the app begins with an empty database. */
    fun askForFreshStart(context: Context) {
        runCatching { mark(context, "fresh_start").createNewFile() }
    }

    /** Must run before anything opens the database. Returns true if it was replaced. */
    fun prepare(context: Context): Boolean {
        val wanted = mark(context, "fresh_start")
        if (!wanted.exists()) return false
        parts.forEach { part ->
            val file = context.getDatabasePath(DATABASE + part)
            val copy = context.getDatabasePath("$DATABASE.damaged$part")
            copy.delete()
            if (file.exists() && !file.renameTo(copy)) file.delete()
        }
        mark(context, "refill_start").createNewFile()
        return wanted.delete()
    }

    internal fun deleteCopy(context: Context) = parts.forEach { context.getDatabasePath("$DATABASE.damaged$it").delete() }

    /** Settings survive, but Start has to be filled with tiles again. */
    internal fun refill(context: Context) = object : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences) = mark(context, "refill_start").exists()
        override suspend fun migrate(currentData: Preferences) = currentData.toMutablePreferences().apply { SettingsRepository.forgetStart(this) }
        override suspend fun cleanUp() {
            mark(context, "refill_start").delete()
        }
    }

    private fun mark(context: Context, name: String) = File(context.noBackupFilesDir, name)
}
