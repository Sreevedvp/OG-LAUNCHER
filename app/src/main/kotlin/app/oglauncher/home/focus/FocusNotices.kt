package app.oglauncher.home.focus

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.domain.limits.LimitStage
import app.oglauncher.core.domain.limits.LimitStatus
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.home.MainActivity
import app.oglauncher.home.R
import app.oglauncher.home.safety.CrashLogActivity
import app.oglauncher.home.stats.StatsActivity

/** Everything Focus says outside the app. */
object FocusNotices {
    const val WATCHING_ID = 1
    private const val FINISHED_ID = 2
    private const val WEEKLY_ID = 3
    private const val GAP_ID = 4
    private const val CRASH_ID = 5
    private const val LIMIT_ID = 100
    private const val QUIET = "watching"
    private const val ALERTS = "alerts"
    private const val WEEKLY = "weekly"

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun watching(context: Context, lock: RunningLock?): Notification {
        channels(context)
        return NotificationCompat.Builder(context, QUIET)
            .setSmallIcon(DesignR.drawable.ic_og_mark)
            .setContentTitle(context.getString(if (lock != null) R.string.lock_running else R.string.limits_running))
            .setContentIntent(open(context))
            .setOngoing(true)
            .setSilent(true)
            .apply {
                if (lock != null) {
                    // Android counts down by itself, so nothing has to be redrawn.
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    setWhen(lock.timer.saved.wall + lock.timer.remaining)
                    setShowWhen(true)
                    // Android 16 and later turn this into a chip in the status bar. Ours takes its place when shown.
                    setRequestPromotedOngoing(!Settings.canDrawOverlays(context))
                    setContentText(context.getString(R.string.lock_running_text))
                }
            }.build()
    }

    fun update(context: Context, lock: RunningLock?) = post(context, WATCHING_ID, watching(context, lock))

    fun lockFinished(context: Context) = post(
        context, FINISHED_ID,
        alert(context, context.getString(R.string.lock_finished), context.getString(R.string.lock_finished_text)),
    )

    /** Blocking works again, but there was a gap. */
    fun lockInterrupted(context: Context) = post(
        context, GAP_ID, alert(context, context.getString(R.string.lock_interrupted), context.getString(R.string.lock_interrupted_text)),
    )

    /** Android will not let us start again by ourselves. Opening Start does it. */
    fun lockStopped(context: Context) = post(
        context, GAP_ID,
        alert(
            context, context.getString(R.string.lock_stopped), context.getString(R.string.lock_stopped_text),
            PendingIntent.getActivity(context, GAP_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE),
        ),
    )

    fun limit(context: Context, status: LimitStatus, app: String?) {
        val name = app ?: context.getString(R.string.whole_phone)
        val title = context.getString(if (status.stage == LimitStage.REACHED) R.string.limit_reached else R.string.limit_near, name)
        val text = context.getString(R.string.limit_used, UsageSummary.duration(status.usedMs), UsageSummary.duration(status.allowedMs))
        post(context, LIMIT_ID + (status.rule.id % 1000).toInt(), alert(context, title, text))
    }

    fun crashed(context: Context) = post(
        context, CRASH_ID,
        NotificationCompat.Builder(context.also(::channels), QUIET)
            .setSmallIcon(DesignR.drawable.ic_og_mark)
            .setContentTitle(context.getString(R.string.crash_notice))
            .setContentText(context.getString(R.string.crash_notice_text))
            .setContentIntent(PendingIntent.getActivity(context, CRASH_ID, Intent(context, CrashLogActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build(),
    )

    fun weekly(context: Context, title: String, lines: List<String>) {
        channels(context)
        post(
            context, WEEKLY_ID,
            NotificationCompat.Builder(context, WEEKLY)
                .setSmallIcon(DesignR.drawable.ic_og_mark)
                .setContentTitle(title)
                .setContentText(lines.first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .setContentIntent(PendingIntent.getActivity(context, WEEKLY_ID, StatsActivity.weekIntent(context), PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun alert(context: Context, title: String, text: String, opens: PendingIntent = open(context)): Notification {
        channels(context)
        return NotificationCompat.Builder(context, ALERTS)
            .setSmallIcon(DesignR.drawable.ic_og_mark)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(opens)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    private fun post(context: Context, id: Int, notification: Notification) {
        if (!allowed(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Withdrawn a moment ago.
        }
    }

    private fun open(context: Context) = PendingIntent.getActivity(
        context, 0, Intent(context, FocusActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun channels(context: Context) = context.getSystemService(NotificationManager::class.java).createNotificationChannels(
        listOf(
            NotificationChannel(QUIET, context.getString(R.string.channel_watching), NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(ALERTS, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(WEEKLY, context.getString(R.string.channel_weekly), NotificationManager.IMPORTANCE_DEFAULT),
        ),
    )
}

/** Picks a lock or limit up again after a restart or an update. */
class RestartReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CHECK -> LockWatch.check(context)
            Intent.ACTION_BOOT_COMPLETED -> GuardService.ensure(context)
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                LockWatch.end(context)
                GuardService.ensure(context)
            }
        }
    }

    companion object {
        const val CHECK = "app.oglauncher.home.CHECK_LOCK"
    }
}
