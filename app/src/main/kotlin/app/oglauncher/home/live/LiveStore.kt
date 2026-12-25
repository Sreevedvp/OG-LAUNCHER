package app.oglauncher.home.live

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.scale
import app.oglauncher.core.data.AppScope
import app.oglauncher.home.BuildConfig
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppNews(val count: Int, val title: String, val text: String)
/** One notification, as shown in the hub. */
data class Notice(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val time: Long,
    val canClear: Boolean,
    val open: PendingIntent?,
)
/** The song an app is playing, or the last one it played. */
data class NowPlaying(val packageName: String, val title: String, val artist: String, val cover: ImageBitmap?, val isPlaying: Boolean)

enum class MusicButton { PLAY, NEXT, PREVIOUS }

/** What the music app reports, playing or paused. [positionMs] was true at [at], in elapsed time. */
data class Track(
    val packageName: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val positionMs: Long,
    val lengthMs: Long,
    val at: Long,
)

/** Notification text lives only here, in memory. It is never written to disk. */
@Singleton
class LiveStore @Inject constructor(private val last: LastPlayed, @param:AppScope private val scope: CoroutineScope) {
    private val _news = MutableStateFlow<Map<String, AppNews>>(emptyMap())
    private val _playing = MutableStateFlow<Map<String, NowPlaying>>(emptyMap())
    private val _notices = MutableStateFlow<List<Notice>>(emptyList())
    private val _connected = MutableStateFlow(false)
    private val _track = MutableStateFlow<Track?>(null)
    val track: StateFlow<Track?> = _track
    val news: StateFlow<Map<String, AppNews>> = _news
    /** By package. Stays after the music stops. */
    val playing: StateFlow<Map<String, NowPlaying>> = _playing
    val notices: StateFlow<List<Notice>> = _notices

    /** False until notification access is allowed. */
    val connected: StateFlow<Boolean> = _connected

    /** Set by the listener while it is connected. */
    internal var dismisser: ((String) -> Unit)? = null

    init {
        scope.launch(Dispatchers.IO) {
            val old = last.load()
            _playing.update { old + it }
        }
    }

    fun dismiss(notice: Notice) {
        dismisser?.invoke(notice.key)
    }

    fun dismissAll() = _notices.value.filter { it.canClear }.forEach(::dismiss)

    internal fun show(all: Array<StatusBarNotification>?) {
        _connected.value = true
        _notices.value = all.orEmpty().filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            // Standing notes from Android itself, and our own, are not news.
            .filter { it.isClearable || (it.packageName != "android" && it.packageName != BuildConfig.APPLICATION_ID) }
            .map(::notice).filter { it.title.isNotBlank() || it.text.isNotBlank() }.sortedByDescending { it.time }
        _news.value = all.orEmpty().filter(::isNews).groupBy { it.packageName }.mapValues { (_, list) ->
            val newest = list.maxBy { it.postTime }.notification
            AppNews(
                // An app may report several messages in one notification.
                count = list.sumOf { it.notification.number.coerceAtLeast(1) },
                title = newest.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                text = (newest.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: newest.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
            )
        }
    }

    private fun notice(item: StatusBarNotification) = Notice(
        key = item.key,
        packageName = item.packageName,
        title = item.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
        text = item.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
        time = item.postTime,
        canClear = item.isClearable,
        open = item.notification.contentIntent,
    )

    /** Null when nothing plays any more. The last song stays. */
    internal fun play(value: NowPlaying?) {
        val before = value?.let { _playing.value[it.packageName] }
        // Apps report the same song again and again, each time with a new copy of its cover.
        val song = if (before?.cover != null && value.title == before.title && value.artist == before.artist) value.copy(cover = before.cover) else value
        _playing.update { all ->
            val resting = all.mapValues { (name, old) -> if (name != song?.packageName && old.isPlaying) old.copy(isPlaying = false) else old }
            if (song == null) resting else resting + (song.packageName to song)
        }
        if (song != null && song.copy(isPlaying = true) != before?.copy(isPlaying = true)) scope.launch(Dispatchers.IO) { last.save(song) }
    }

    fun forgetMusic() {
        _playing.value = emptyMap()
        scope.launch(Dispatchers.IO) { last.clear() }
    }

    /** Set while a music app can be controlled directly. */
    internal var player: MediaController.TransportControls? = null

    /** False when there is no such app; headset signals are the way then. */
    fun press(button: MusicButton): Boolean {
        val controls = player ?: return false
        when (button) {
            MusicButton.PLAY -> if (_track.value?.isPlaying == true) controls.pause() else controls.play()
            MusicButton.NEXT -> controls.skipToNext()
            MusicButton.PREVIOUS -> controls.skipToPrevious()
        }
        return true
    }

    internal fun follow(value: Track?) {
        _track.value = value
    }

    internal fun clear() {
        _track.value = null
        player = null
        _news.value = emptyMap()
        _notices.value = emptyList()
        _connected.value = false
        dismisser = null
        play(null)
    }

    /** Leaves out progress bars, running services, and the headers of grouped notifications. */
    private fun isNews(item: StatusBarNotification): Boolean =
        !item.isOngoing && item.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
}

@AndroidEntryPoint
class OgNotificationListener : NotificationListenerService() {
    @Inject lateinit var store: LiveStore

    private val sessions by lazy { getSystemService(MediaSessionManager::class.java) }
    private val me by lazy { ComponentName(this, OgNotificationListener::class.java) }
    private var controller: MediaController? = null
    private var watched: List<Pair<MediaController, MediaController.Callback>> = emptyList()

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    /** One for each app, because any of them may start playing next. */
    private fun watcher() = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = choose()
        override fun onPlaybackStateChanged(state: PlaybackState?) = choose()
        override fun onSessionDestroyed() = follow(watched.map { it.first }.filter { it.metadata != null && it.playbackState != null })
    }

    override fun onListenerConnected() {
        store.dismisser = { key -> runCatching { cancelNotification(key) } }
        refresh()
        try {
            sessions.addOnActiveSessionsChangedListener(sessionListener, me, Handler(Looper.getMainLooper()))
            follow(sessions.getActiveSessions(me))
        } catch (_: SecurityException) {
            // Access was withdrawn while connecting.
        }
    }

    override fun onListenerDisconnected() {
        sessions.removeOnActiveSessionsChangedListener(sessionListener)
        unwatch()
        controller = null
        store.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        // Android throws if the connection dropped a moment ago.
        runCatching { store.show(activeNotifications) }
    }

    private fun track(from: MediaController, data: MediaMetadata) = Track(
        packageName = nameOf(from),
        title = titleOf(data),
        artist = artistOf(data),
        isPlaying = from.playbackState?.state in PLAYING,
        positionMs = from.playbackState?.position ?: 0,
        lengthMs = data.getLong(MediaMetadata.METADATA_KEY_DURATION),
        at = from.playbackState?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
    )

    private fun follow(active: List<MediaController>) {
        unwatch()
        watched = active.map { it to watcher().also(it::registerCallback) }
        choose()
    }

    private fun unwatch() {
        watched.forEach { (from, watcher) -> from.unregisterCallback(watcher) }
        watched = emptyList()
    }

    /** What is playing wins, then what played last, then anything that has a song to show. */
    private fun choose() {
        val all = watched.map { it.first }
        controller = all.firstOrNull { it.playbackState?.state in PLAYING }
            ?: all.firstOrNull { it.sessionToken == controller?.sessionToken && it.metadata != null }
            ?: all.firstOrNull { it.metadata != null } ?: all.firstOrNull()
        publish()
    }

    private fun publish() {
        val current = controller
        val data = current?.metadata
        store.follow(if (current != null && data != null) track(current, data) else null)
        store.player = current?.transportControls
        val title = data?.let(::titleOf)
        if (current == null || data == null || title.isNullOrBlank()) return store.play(null)
        store.play(NowPlaying(nameOf(current), title, artistOf(data), coverOf(data), current.playbackState?.state in PLAYING))
    }

    // YouTube Music, Spotify and others fill in different fields, so every usual place is tried.
    private fun titleOf(data: MediaMetadata) = first(data, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
    private fun artistOf(data: MediaMetadata) = first(
        data, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_AUTHOR,
    )

    private fun first(data: MediaMetadata, vararg keys: String) = keys.firstNotNullOfOrNull { key -> data.getText(key)?.toString()?.takeIf { it.isNotBlank() } }.orEmpty()

    private fun coverOf(data: MediaMetadata): ImageBitmap? {
        val keys = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val picture = keys.firstNotNullOfOrNull { data.getBitmap(it) } ?: return null
        val shrink = COVER_PX.toFloat() / maxOf(picture.width, picture.height)
        return (if (shrink < 1f) picture.scale((picture.width * shrink).toInt().coerceAtLeast(1), (picture.height * shrink).toInt().coerceAtLeast(1)) else picture).asImageBitmap()
    }

    /** Our own test player stands in for YouTube Music. */
    private fun nameOf(from: MediaController) = if (BuildConfig.DEBUG && from.packageName == packageName) "com.google.android.apps.youtube.music" else from.packageName

    companion object {
        /** A song that is still loading counts as playing. */
        private val PLAYING = setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING)

        fun isAllowed(context: Context): Boolean = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun openAccess(context: Context) {
            val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            val ours = if (Build.VERSION.SDK_INT >= 30) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, OgNotificationListener::class.java).flattenToString())
            } else {
                list
            }
            // Not every phone has the page for a single app.
            runCatching { context.startActivity(ours) }.onFailure { runCatching { context.startActivity(list) } }
        }

        /** After an update of this app Android sometimes forgets to connect it again. */
        fun reconnect(context: Context, store: LiveStore) {
            if (isAllowed(context) && !store.connected.value) runCatching { requestRebind(ComponentName(context, OgNotificationListener::class.java)) }
        }

        private const val COVER_PX = 640
    }
}
