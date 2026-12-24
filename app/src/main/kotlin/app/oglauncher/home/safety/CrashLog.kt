package app.oglauncher.home.safety

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import app.oglauncher.core.domain.safety.CrashCause
import app.oglauncher.core.domain.safety.CrashReport
import app.oglauncher.home.BuildConfig
import java.io.File
import java.time.Instant

/** Something that ended the app. [details] is what a developer needs. */
data class CrashEntry(val at: Long, val cause: CrashCause, val signature: String, val details: String) {
    /** Being stopped by the phone is worth knowing, but not a crash. */
    val isCrash: Boolean get() = cause != CrashCause.STOPPED
}

/**
 * Remembers crashes on the phone, in plain files, because the database may be the very thing that broke.
 * Freezes, crashes in native code and being stopped cannot be seen from inside; Android 11 and later tell us
 * about those afterwards. Nothing is ever sent anywhere.
 */
object CrashLog {
    private const val KEEP = 30
    private const val MOST_TEXT = 60_000

    private fun folder(context: Context) = File(context.noBackupFilesDir, "crashes").apply { mkdirs() }
    private fun store(context: Context) = context.getSharedPreferences("crash_log", Context.MODE_PRIVATE)

    /** Runs while the app is going down: short, and without anything that could fail in a new way. */
    fun write(context: Context, thread: Thread, error: Throwable) {
        val now = System.currentTimeMillis()
        val text = "${phone()}\nThread: ${thread.name}\n\n${error.stackTraceToString()}".take(MOST_TEXT)
        File(folder(context), "$now.txt").writeText(text)
        folder(context).listFiles().orEmpty().sortedByDescending { it.name }.drop(KEEP).forEach { it.delete() }
    }

    /** Newest first. */
    fun read(context: Context): List<CrashEntry> {
        val own = folder(context).listFiles().orEmpty().mapNotNull { file ->
            val at = file.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
            val text = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
            val trace = text.substringAfter("\n\n")
            CrashEntry(at, CrashReport.causeOf(trace), CrashReport.signature(trace), text)
        }
        val cleared = store(context).getLong("cleared", 0)
        val system = if (Build.VERSION.SDK_INT >= 30) fromAndroid(context).filter { it.at > cleared } else emptyList()
        return (own + system).sortedByDescending { it.at }
    }

    fun clear(context: Context) {
        folder(context).listFiles().orEmpty().forEach { it.delete() }
        store(context).edit().putLong("cleared", System.currentTimeMillis()).apply()
    }

    /** True once for each new crash, so it is mentioned only once. */
    fun hasNews(context: Context): Boolean {
        val newest = folder(context).list().orEmpty().mapNotNull { it.substringBefore('.').toLongOrNull() }.maxOrNull() ?: return false
        if (newest <= store(context).getLong("told", 0)) return false
        store(context).edit().putLong("told", newest).apply()
        return true
    }

    /** Everything as one text, to send to whoever looks after the app. */
    fun export(entries: List<CrashEntry>): String =
        entries.joinToString("\n\n----------\n\n") { "${Instant.ofEpochMilli(it.at)}  ${it.cause}\n${it.signature}\n\n${it.details}" }

    private fun phone() = "OG Launcher ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nAndroid ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"

    @RequiresApi(30)
    private fun fromAndroid(context: Context): List<CrashEntry> = runCatching {
        context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 0).mapNotNull { exit ->
            val (cause, name) = when (exit.reason) {
                ApplicationExitInfo.REASON_ANR -> CrashCause.FROZE to "ANR"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> CrashCause.NATIVE to "Native crash"
                ApplicationExitInfo.REASON_LOW_MEMORY -> CrashCause.STOPPED to "Low memory"
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> CrashCause.STOPPED to "Used too much battery or processor"
                ApplicationExitInfo.REASON_USER_REQUESTED -> CrashCause.STOPPED to "Force stopped"
                // Ordinary crashes are in our own files, with more detail.
                else -> return@mapNotNull null
            }
            // The trace of a freeze is text; a native one is not.
            val trace = if (cause == CrashCause.FROZE) runCatching { exit.traceInputStream?.bufferedReader()?.use { it.readText().take(MOST_TEXT) } }.getOrNull() else null
            CrashEntry(exit.timestamp, cause, name, listOfNotNull(phone(), exit.description, trace).joinToString("\n\n"))
        }
    }.getOrDefault(emptyList())
}
