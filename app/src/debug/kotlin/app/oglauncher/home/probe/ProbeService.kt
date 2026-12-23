package app.oglauncher.home.probe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.ServiceCompat

/** Logs how late usage events arrive, and covers one chosen app. Phase 0 experiment. */
class ProbeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val usage by lazy { getSystemService(UsageStatsManager::class.java) }
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var blockedPackage: String? = null
    private var overlay: View? = null
    private var lastEventAt = 0L

    private val poll = object : Runnable {
        override fun run() {
            readNewEvents()
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = NotificationChannel(TAG, TAG, NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val notification = Notification.Builder(this, TAG)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("OG probe running")
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notification, type)

        blockedPackage = intent?.getStringExtra(EXTRA_BLOCK)
        lastEventAt = System.currentTimeMillis()
        handler.removeCallbacks(poll)
        handler.post(poll)
        Log.i(TAG, "started block=$blockedPackage")
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        hideOverlay()
    }

    private fun readNewEvents() {
        val now = System.currentTimeMillis()
        val events = query(lastEventAt + 1, now + 1) ?: return
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            lastEventAt = maxOf(lastEventAt, event.timeStamp)
            if (event.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            Log.i(TAG, "resumed ${event.packageName} delayMs=${now - event.timeStamp}")
            if (event.packageName == blockedPackage) showOverlay(event.timeStamp) else hideOverlay()
        }
    }

    @Suppress("DEPRECATION")
    private fun query(from: Long, to: Long): UsageEvents? =
        if (Build.VERSION.SDK_INT >= 35) {
            usage.queryEvents(UsageEventsQuery.Builder(from, to).build())
        } else {
            usage.queryEvents(from, to)
        }

    private fun showOverlay(openedAt: Long) {
        if (overlay != null) return
        val view = TextView(this).apply {
            text = "blocked"
            textSize = 48f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(0, 80, 239))
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener { Log.i(TAG, "overlay focus=$it") }
        windows.addView(
            view,
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE,
            ),
        )
        overlay = view
        Log.i(TAG, "overlay shown afterMs=${System.currentTimeMillis() - openedAt}")
    }

    private fun hideOverlay() {
        overlay?.let(windows::removeView)
        overlay = null
    }

    companion object {
        const val EXTRA_BLOCK = "block"
        private const val TAG = "OgProbe"
        private const val POLL_MS = 250L
    }
}
