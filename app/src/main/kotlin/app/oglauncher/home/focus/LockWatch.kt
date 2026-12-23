package app.oglauncher.home.focus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import app.oglauncher.home.safety.SafeMode

/**
 * Notices when the phone stopped the guard in the middle of a lock. A mark is left while a lock is watched;
 * finding an old mark at the start means the last watch did not end by itself.
 */
object LockWatch {
    private const val LOCK = "lock"
    private const val BOOT = "boot"
    private const val ENDS = "ends"
    private const val LOOK_EVERY_MS = 5 * 60_000L

    /** Returns true if watching this lock was interrupted. */
    fun begin(context: Context, lockId: Long, endsAtElapsed: Long): Boolean {
        val store = store(context)
        val interrupted = store.getLong(LOCK, -1) == lockId && store.getInt(BOOT, -1) == boot(context)
        store.edit().putLong(LOCK, lockId).putInt(BOOT, boot(context)).putLong(ENDS, endsAtElapsed).apply()
        look(context)
        return interrupted
    }

    /** The lock is over, or the coming interruption is expected, as with an update. */
    fun end(context: Context) {
        store(context).edit().clear().apply()
        alarms(context).cancel(intent(context))
    }

    /** Called every few minutes while the phone is awake. */
    fun check(context: Context) {
        val store = store(context)
        if (store.getInt(BOOT, -1) != boot(context) || SystemClock.elapsedRealtime() >= store.getLong(ENDS, 0) || SafeMode.isOn(context)) return
        look(context)
        if (!GuardService.isRunning && !GuardService.ensure(context)) FocusNotices.lockStopped(context)
    }

    /** Does not wake a sleeping phone: nobody can open an app then. */
    private fun look(context: Context) = alarms(context).set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + LOOK_EVERY_MS, intent(context))

    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, RestartReceiver::class.java).setAction(RestartReceiver.CHECK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)
    private fun boot(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    private fun store(context: Context) = context.getSharedPreferences("lock_watch", Context.MODE_PRIVATE)
}
