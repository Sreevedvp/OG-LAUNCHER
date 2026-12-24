package app.oglauncher.home.live

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.SystemApps
import app.oglauncher.core.data.SystemRole
import app.oglauncher.core.data.UsageRepository
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.domain.usage.DayUsage
import app.oglauncher.home.stats.StatsActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** What a tile shows when it turns over. */
sealed interface TileBack {
    data class Message(val title: String, val text: String) : TileBack
    data class Music(val playing: NowPlaying) : TileBack
    data object Clock : TileBack
    data class Battery(val percent: Int, val charging: Boolean) : TileBack
    data class ScreenTime(val today: DayUsage) : TileBack
    data class Photos(val uris: List<String>) : TileBack
}

/** Today so far, and yesterday to compare it with. */
@Immutable
data class Tally(val today: DayUsage, val yesterday: DayUsage?)

/** Minutes in finished locks. Kept apart from screen time. */
@Immutable
data class FocusTally(
    /** The last seven days, today last. */
    val days: List<Pair<LocalDate, Int>> = List(7) { LocalDate.now().minusDays(6L - it) to 0 },
    val streak: Int = 0,
    val done: Int = 0,
    val total: Int = 0,
    val isRunning: Boolean = false,
) {
    val today: Int get() = days.last().second
}

@Immutable
data class LiveContent(
    val backs: Map<String, TileBack> = emptyMap(),
    val counts: Map<String, Int> = emptyMap(),
    /** Null until usage access is allowed. */
    val tally: Tally? = null,
    val focus: FocusTally = FocusTally(),
) {
    /** Our own package has two icons; only Stats shows screen time. */
    fun backFor(app: AppRow): TileBack? = backs[app.packageName]?.takeUnless { it is TileBack.ScreenTime && app.activityName != StatsActivity::class.java.name }
}

/** Decides which package gets which live face. Keys are package names. */
class LiveTiles @Inject constructor(
    @ApplicationContext private val context: Context,
    store: LiveStore,
    settings: SettingsRepository,
    usage: UsageRepository,
    private val locks: LockRepository,
    private val systemApps: SystemApps,
) {
    private val inputs = combine(store.news, store.playing, battery(), ::Triple)

    val content: Flow<LiveContent> = combine(inputs, settings.settings, usage.today(), focus()) { (news, playing, battery), options, today, focus ->
        (if (options.liveTiles) build(news, playing, battery, options, today) else LiveContent(tally = today)).copy(focus = focus)
    }.distinctUntilChanged()

    private fun build(news: Map<String, AppNews>, playing: Map<String, NowPlaying>, battery: TileBack.Battery?, options: OgSettings, today: Tally?): LiveContent {
        val backs = HashMap<String, TileBack>()
        systemApps.packageFor(SystemRole.CLOCK)?.let { backs[it] = TileBack.Clock }
        battery?.let { value -> systemApps.packageFor(SystemRole.SETTINGS)?.let { backs[it] = value } }
        if (options.photos.isNotEmpty()) {
            systemApps.packageFor(SystemRole.PHOTOS)?.let { backs[it] = TileBack.Photos(options.photos.sorted()) }
        }
        if (today != null) backs[context.packageName] = TileBack.ScreenTime(today.today)
        // Anything new matters more than an app's everyday face.
        if (!options.hideMessageText) {
            news.forEach { (name, item) -> if (item.title.isNotBlank() || item.text.isNotBlank()) backs[name] = TileBack.Message(item.title, item.text) }
        }
        playing.forEach { (name, song) -> backs[name] = TileBack.Music(song) }
        return LiveContent(backs, news.mapValues { it.value.count }, today)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun UsageRepository.today(): Flow<Tally?> = dates().flatMapLatest { days(it.minusDays(1), it) }.map { days ->
        if (isAllowed()) Tally(today = days.last(), yesterday = days.first().takeIf { it.millis > 0 }) else null
    }.onStart { emit(null) }

    private fun focus(): Flow<FocusTally> = combine(locks.past, locks.summary, locks.running, dates()) { past, summary, running, today ->
        val done = past.filter { it.completed }
        FocusTally(
            days = List(7) { today.minusDays(6L - it) }.map { day -> day to done.filter { it.date == day }.sumOf { it.minutes } },
            streak = summary.streakDays, done = summary.completed, total = summary.minutes, isRunning = running != null,
        )
    }

    /** Emits today, then again at midnight or when the clock is changed. */
    private fun dates(): Flow<LocalDate> = broadcasts(
        Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
    ).map { LocalDate.now() }.distinctUntilChanged()

    private fun broadcasts(vararg actions: String): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        val filter = IntentFilter().apply { actions.forEach(::addAction) }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private fun battery(): Flow<TileBack.Battery?> = callbackFlow {
        fun send(intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) {
                trySend(TileBack.Battery(level * 100 / scale, intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0))
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = send(intent)
        }
        trySend(null)
        send(ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED))
        awaitClose { context.unregisterReceiver(receiver) }
    }
}
