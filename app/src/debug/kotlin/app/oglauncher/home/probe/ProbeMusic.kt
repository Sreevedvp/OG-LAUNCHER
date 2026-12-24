package app.oglauncher.home.probe

import android.app.Activity
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import androidx.core.graphics.createBitmap

/** A silent music app, to test the lock's MP3 mode without one. */
class ProbeMusic : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.hasExtra("stop")) {
            session?.release()
            session = null
        } else if (session == null) {
            start()
        }
        finish()
    }

    private fun start() {
        val music = MediaSession(applicationContext, "probe")
        session = music
        var song = 1
        val cover = createBitmap(900, 900).apply { eraseColor(Color.rgb(120, 40, 160)) }
        var playing = true
        fun publish() {
            music.setMetadata(
                MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Song $song").putString(MediaMetadata.METADATA_KEY_ARTIST, "The Probes")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover).build(),
            )
            music.setPlaybackState(
                PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                    .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 30_000, 1f, SystemClock.elapsedRealtime()).build(),
            )
        }
        music.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { playing = true; publish() }
            override fun onPause() { playing = false; publish() }
            override fun onSkipToNext() { song++; publish() }
            override fun onSkipToPrevious() { song--; publish() }
        })
        publish()
        music.isActive = true
    }

    private companion object {
        var session: MediaSession? = null
    }
}
