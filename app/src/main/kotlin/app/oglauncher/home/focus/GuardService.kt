package app.oglauncher.home.focus

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.LimitNews
import app.oglauncher.core.data.LimitRepository
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.SystemApps
import app.oglauncher.core.data.UsageReader
import app.oglauncher.core.design.Accent
import app.oglauncher.core.domain.limits.LimitStage
import app.oglauncher.core.domain.limits.LimitStatus
import app.oglauncher.core.domain.lock.Guard
import app.oglauncher.core.domain.lock.Verdict
import app.oglauncher.core.domain.usage.ForegroundTracker
import app.oglauncher.home.island.IslandWindow
import app.oglauncher.home.safety.SafeMode
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Watches which app is on screen while a lock is running or a limit is set, and steps in when needed.
 * It sleeps whenever the screen is off, and stops itself when there is nothing to watch.
 */
@AndroidEntryPoint
class GuardService : Service() {
    @Inject lateinit var locks: LockRepository
    @Inject lateinit var limits: LimitRepository
    @Inject lateinit var reader: UsageReader
    @Inject lateinit var apps: AppRepository
    @Inject lateinit var systemApps: SystemApps
    @Inject lateinit var settings: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val screenOn = MutableStateFlow(true)
    private val tracker = ForegroundTracker()
    private val island by lazy { IslandWindow(this) }
    private var readUntil = 0L

    private var statuses: List<LimitStatus> = emptyList()
    private var statusesAt = 0L
    private var statusesFor: List<String> = emptyList()
    private val told = HashSet<String>()
    private var watching: Long? = null
    private var isWatching = false
    private val current by lazy { locks.running.stateIn(scope, SharingStarted.Eagerly, null) }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn.value = intent.action == Intent.ACTION_SCREEN_ON
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, FocusNotices.WATCHING_ID, FocusNotices.watching(this, null), type)
        if (SafeMode.isOn(this)) return stopSelf()
        isWatching = true
        isRunning = true
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        val screen = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(this, screenReceiver, screen, ContextCompat.RECEIVER_NOT_EXPORTED)
        // To know what is on screen already, look back a little.
        readUntil = System.currentTimeMillis() - LOOK_BACK_MS
        apps.start()
        scope.launch { watch() }
        scope.launch(Dispatchers.Main) {
            // Nothing is drawn while the screen is off.
            combine(current, settings.settings, screenOn) { lock, options, on -> lock.takeIf { on && options.island } to Accent.named(options.accent) }
                .collect { (lock, accent) -> island.show(lock, accent) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (!isWatching) return scope.cancel()
        isRunning = false
        unregisterReceiver(screenReceiver)
        island.destroy()
        scope.cancel()
    }

    private suspend fun watch() {
        val watched = combine(
            locks.running.map { lock -> lock?.let { it.id to it.allowed } }.distinctUntilChanged(),
            limits.rules.distinctUntilChanged(),
            screenOn,
        ) { lock, rules, on -> Triple(lock, rules, on) }

        watched.collectLatest { (lock, rules, on) ->
            // Also closes a lock that ran out while we were not running.
            if (locks.checkpoint()) FocusNotices.lockFinished(this)
            watchForInterruptions()
            if (lock == null && rules.isEmpty()) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@collectLatest
            }
            FocusNotices.update(this, locks.running.first())
            statusesAt = 0
            if (!on) return@collectLatest
            val stoppable = apps.installed.first().mapTo(HashSet()) { it.packageName }
            val always = systemApps.alwaysAllowed()
            var savedAt = System.currentTimeMillis()
            while (scope.isActive) {
                val now = System.currentTimeMillis()
                val pause = try {
                    look(stoppable, always, locked = lock != null, hasLimits = rules.isNotEmpty())
                } catch (e: RuntimeException) {
                    // One bad answer from the system must not end the watch.
                    Log.w(TAG, "Check failed", e)
                    LOCK_EVERY_MS
                }
                if (lock != null && (now - savedAt >= SAVE_EVERY_MS || now < savedAt || isOver())) {
                    savedAt = now
                    if (locks.checkpoint()) FocusNotices.lockFinished(this)
                }
                delay(pause)
            }
        }
    }

    private suspend fun watchForInterruptions() {
        val lock = locks.running.first()
        if (lock?.id == watching && lock != null) return
        watching = lock?.id
        if (lock == null) return LockWatch.end(this)
        if (LockWatch.begin(this, lock.id, lock.timer.saved.elapsed + lock.timer.remaining)) FocusNotices.lockInterrupted(this)
    }

    private fun isOver(): Boolean = current.value?.leftNow() == 0L

    /** Returns how long to wait before looking again. */
    private suspend fun look(stoppable: Set<String>, always: Set<String>, locked: Boolean, hasLimits: Boolean): Long {
        val now = System.currentTimeMillis()
        if (now < readUntil) readUntil = now - 1_000
        reader.read(readUntil + 1, now + 1)?.let { raw ->
            tracker.apply(raw.events)
            raw.events.maxOfOrNull { it.at }?.let { readUntil = maxOf(readUntil, it) }
        }
        val onScreen = tracker.onScreen
        val lock: RunningLock? = if (locked) current.value ?: locks.running.first() else null
        val nextStage = if (hasLimits) updateLimits(onScreen, now) else null

        val guard = Guard(stoppable, always, lock?.allowed, statuses, inCall())
        when (val verdict = guard.judge(onScreen)) {
            Verdict.Allow -> Unit
            is Verdict.StoppedByLock -> {
                stop(verdict.packageName, ruleId = null)
                lock?.let { locks.countAttempt(it.id) }
                return AFTER_STOP_MS
            }
            is Verdict.StoppedByLimit -> {
                stop(verdict.packageName, verdict.status.rule.id)
                return AFTER_STOP_MS
            }
        }
        if (lock != null) return LOCK_EVERY_MS
        return minOf(LIMIT_EVERY_MS, nextStage ?: LIMIT_EVERY_MS).coerceAtLeast(LOCK_EVERY_MS)
    }

    /** Reads usage only when it can matter: another app came up, a stage is due, or a while has passed. */
    private suspend fun updateLimits(onScreen: List<String>, now: Long): Long? {
        val using = onScreen.isNotEmpty()
        val due = statuses.filter { it.rule.packageName == null || it.rule.packageName in onScreen }.mapNotNull { it.untilNextStageMs }.minOrNull()
        val age = now - statusesAt
        if (statusesAt == 0L || age < 0 || onScreen != statusesFor || (using && (age >= REFRESH_MS || (due != null && age >= due)))) {
            statuses = limits.current()
            statusesAt = now
            statusesFor = onScreen
            statuses.forEach { announce(it) }
        }
        return if (using && due != null) (due - (now - statusesAt)).coerceAtLeast(0) else null
    }

    private suspend fun announce(status: LimitStatus) {
        val news = when (status.stage) {
            LimitStage.CLEAR -> return
            LimitStage.WARN -> LimitNews.WARNED
            LimitStage.REACHED -> LimitNews.REACHED
        }
        val key = "${LocalDate.now()} ${status.rule.id} ${status.allowedMs} $news"
        if (told.add(key) && limits.isNews(status.rule.id, news)) {
            val name = status.rule.packageName?.let { wanted -> apps.installed.first().firstOrNull { it.packageName == wanted }?.label ?: wanted }
            FocusNotices.limit(this, status, name)
        }
    }

    private fun inCall(): Boolean = getSystemService(AudioManager::class.java).mode in CALL_MODES

    private fun stop(packageName: String, ruleId: Long?) {
        startActivity(BlockActivity.intent(this, packageName, ruleId))
    }

    companion object {
        /** In this process. After the phone kills it, this is false again. */
        @Volatile
        var isRunning = false
            private set

        private const val TAG = "GuardService"
        private const val LOOK_BACK_MS = 60 * 60_000L
        private const val LOCK_EVERY_MS = 1_000L
        private const val LIMIT_EVERY_MS = 5_000L
        /** Gives the block page time to appear before judging again. */
        private const val AFTER_STOP_MS = 1_500L
        private const val SAVE_EVERY_MS = 30_000L
        private const val REFRESH_MS = 60_000L
        private val CALL_MODES = setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)

        /** Harmless when there is nothing to watch: the service checks and stops again. */
        fun ensure(context: Context): Boolean {
            if (SafeMode.isOn(context)) return false
            return try {
                ContextCompat.startForegroundService(context, Intent(context, GuardService::class.java))
                true
            } catch (e: IllegalStateException) {
                // Not allowed from the background right now. Opening Start tries again.
                Log.w(TAG, "Could not start", e)
                false
            }
        }
    }
}
