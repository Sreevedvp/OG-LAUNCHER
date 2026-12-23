package app.oglauncher.core.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import app.oglauncher.core.domain.usage.UsageEvent
import app.oglauncher.core.domain.usage.UsageEventType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class RawUsage(val events: List<UsageEvent>, val unlocks: List<Long>)

/** The only place that talks to Android's usage API, which Google is still changing. */
class UsageReader @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = context.getSystemService(UsageStatsManager::class.java)

    @Suppress("DEPRECATION")
    fun isAllowed(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Null when access is missing or the phone has not been unlocked since it started. */
    fun read(from: Long, to: Long): RawUsage? {
        if (!isAllowed()) return null
        val source = query(from, to) ?: return null
        val events = ArrayList<UsageEvent>()
        val unlocks = ArrayList<Long>()
        val event = UsageEvents.Event()
        while (source.getNextEvent(event)) {
            val type = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventType.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventType.PAUSED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventType.SCREEN_OFF
                UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventType.SHUTDOWN
                UsageEvents.Event.DEVICE_STARTUP -> UsageEventType.STARTUP
                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    unlocks += event.timeStamp
                    continue
                }
                else -> continue
            }
            // Time on the home screen is not time in an app.
            if (event.packageName == context.packageName && type == UsageEventType.RESUMED) continue
            events += UsageEvent(event.timeStamp, type, event.packageName.orEmpty(), event.className.orEmpty())
        }
        return RawUsage(events, unlocks)
    }

    @Suppress("DEPRECATION")
    private fun query(from: Long, to: Long): UsageEvents? =
        if (Build.VERSION.SDK_INT >= 35) {
            manager.queryEvents(UsageEventsQuery.Builder(from, to).build())
        } else {
            manager.queryEvents(from, to)
        }
}
