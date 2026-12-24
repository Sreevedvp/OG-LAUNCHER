package app.oglauncher.home.safety

import android.content.Context
import app.oglauncher.core.data.DataCare
import app.oglauncher.core.domain.safety.CrashLoop

/** After three crashes in a row the launcher shows a plain list of apps, which needs none of its own data. */
object SafeMode {
    private const val CRASHES = "crashes"
    private const val ON = "on"

    /** Set at start when a damaged database was just replaced, so the person can be told once. */
    @Volatile
    var historyWasReplaced = false

    fun install(context: Context) {
        historyWasReplaced = DataCare.prepare(context)
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Whatever goes wrong here, the crash itself must still be handled.
            runCatching { CrashLog.write(context, thread, error) }
            runCatching { remember(context, error) }
            next?.uncaughtException(thread, error)
        }
    }

    private fun remember(context: Context, error: Throwable) {
        if (DataCare.isDamage(error)) DataCare.askForFreshStart(context)
        val store = store(context)
        val crashes = CrashLoop.add(store.getString(CRASHES, null).orEmpty().split(',').mapNotNull { it.toLongOrNull() }, System.currentTimeMillis())
        val edit = store.edit().putString(CRASHES, crashes.joinToString(","))
        if (CrashLoop.isLooping(crashes)) edit.putBoolean(ON, true)
        // The process is about to end, so this cannot wait.
        edit.commit()
    }

    fun isOn(context: Context): Boolean = store(context).getBoolean(ON, false)

    fun leave(context: Context, freshStart: Boolean) {
        if (freshStart) DataCare.askForFreshStart(context)
        store(context).edit().clear().commit()
    }

    private fun store(context: Context) = context.getSharedPreferences("safety", Context.MODE_PRIVATE)
}
