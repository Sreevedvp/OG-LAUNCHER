package app.oglauncher.home.live

import android.app.Notification
import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AppNews(val count: Int, val title: String, val text: String)
data class NowPlaying(val packageName: String, val title: String, val artist: String, val cover: ImageBitmap?)

/** Notification text lives only here, in memory. It is never written to disk. */
@Singleton
class LiveStore @Inject constructor() {
    private val _news = MutableStateFlow<Map<String, AppNews>>(emptyMap())
    private val _playing = MutableStateFlow<NowPlaying?>(null)
    val news: StateFlow<Map<String, AppNews>> = _news
    val playing: StateFlow<NowPlaying?> = _playing

    internal fun show(all: Array<StatusBarNotification>?) {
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

    internal fun play(value: NowPlaying?) {
        _playing.value = value
    }

    internal fun clear() {
        _news.value = emptyMap()
        _playing.value = null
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

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private val playback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = store.play(null)
    }

    override fun onListenerConnected() {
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
        controller?.unregisterCallback(playback)
        controller = null
        store.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        // Android throws if the connection dropped a moment ago.
        runCatching { store.show(activeNotifications) }
    }

    private fun follow(active: List<MediaController>) {
        controller?.unregisterCallback(playback)
        controller = active.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: active.firstOrNull()
        controller?.registerCallback(playback)
        publish()
    }

    private fun publish() {
        val current = controller
        val data = current?.metadata
        if (current?.playbackState?.state != PlaybackState.STATE_PLAYING || data == null) return store.play(null)
        val cover: Bitmap? = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data.getBitmap(MediaMetadata.METADATA_KEY_ART)
        store.play(
            NowPlaying(
                current.packageName,
                data.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                data.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                cover?.asImageBitmap(),
            ),
        )
    }
}
