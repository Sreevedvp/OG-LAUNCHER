package app.oglauncher.home.focus

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import app.oglauncher.home.live.MusicButton
import app.oglauncher.home.live.OgNotificationListener
import app.oglauncher.home.live.Track
import java.util.Locale
import kotlinx.coroutines.delay

/** Uses the music app directly when it is known. If not, sends the signals of a headset, which need no permission. */
private class Player(context: Context, private val direct: (MusicButton) -> Boolean) {
    private val audio = context.getSystemService(AudioManager::class.java)

    fun press(button: MusicButton) {
        if (direct(button)) return
        val key = when (button) {
            MusicButton.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MusicButton.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MusicButton.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    fun louder(up: Boolean) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)

    val volume: Float get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
}

/** The phone as a music player: black, plain text, five buttons. */
@Composable
fun LockPlayer(track: Track?, canSee: Boolean, press: (MusicButton) -> Boolean, onChooseMusic: (() -> Unit)?) {
    val context = LocalContext.current
    val player = remember { Player(context, press) }
    var volume by remember { mutableFloatStateOf(player.volume) }
    val playing = track?.isPlaying == true
    Column(Modifier.fillMaxWidth().padding(top = Og.wp(26)), Arrangement.spacedBy(Og.wp(6))) {
        BasicText(track?.title?.ifBlank { null } ?: stringResource(R.string.no_music), style = Og.text(44f, FontWeight.Light), maxLines = 2, overflow = TextOverflow.Ellipsis)
        BasicText(track?.artist?.ifBlank { null } ?: stringResource(if (canSee) R.string.no_music_text else R.string.music_access_text), style = Og.text(23f, color = Og.colors.subtle), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (track != null && track.lengthMs > 0) Progress(track)
        Row(Modifier.fillMaxWidth().padding(vertical = Og.wp(18)), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Round(DesignR.drawable.ic_og_previous, R.string.music_previous, 84f, false) { player.press(MusicButton.PREVIOUS) }
            Round(if (playing) DesignR.drawable.ic_og_pause else DesignR.drawable.ic_og_play, if (playing) R.string.music_pause else R.string.music_play, 118f, true) {
                player.press(MusicButton.PLAY)
            }
            Round(DesignR.drawable.ic_og_next, R.string.music_next, 84f, false) { player.press(MusicButton.NEXT) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Og.wp(16)), Alignment.CenterVertically) {
            Sign("−", R.string.quieter) { player.louder(false); volume = player.volume }
            Line(volume, Modifier.weight(1f))
            Sign("+", R.string.louder) { player.louder(true); volume = player.volume }
        }
        if (!canSee) {
            WideButton(stringResource(R.string.music_access), { OgNotificationListener.openAccess(context) }, Modifier.padding(top = Og.wp(18)), filled = true)
        }
        if (onChooseMusic != null) WideButton(stringResource(R.string.choose_music), onChooseMusic, Modifier.padding(top = Og.wp(18)))
    }
}

@Composable
private fun Progress(track: Track) {
    fun now() = (track.positionMs + if (track.isPlaying) SystemClock.elapsedRealtime() - track.at else 0).coerceIn(0, track.lengthMs)
    var position by remember(track) { mutableLongStateOf(now()) }
    // Only a playing song needs redrawing, once a second.
    LaunchedEffect(track) {
        while (track.isPlaying) {
            position = now()
            delay(1_000)
        }
    }
    Column(Modifier.padding(top = Og.wp(14))) {
        Line(position.toFloat() / track.lengthMs, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = Og.wp(6)), Arrangement.SpaceBetween) {
            BasicText(minutes(position), style = Og.text(17f, color = Og.colors.subtle))
            BasicText(minutes(track.lengthMs), style = Og.text(17f, color = Og.colors.subtle))
        }
    }
}

private fun minutes(millis: Long) = String.format(Locale.getDefault(), "%d:%02d", millis / 60_000, millis / 1_000 % 60)

@Composable
private fun Line(share: Float, modifier: Modifier) = Box(modifier.height(Og.wp(4)).background(Og.colors.foreground.copy(alpha = 0.2f), CircleShape)) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).background(Og.colors.accent, CircleShape))
}

@Composable
private fun Round(icon: Int, label: Int, size: Float, main: Boolean, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.tilt().size(Og.wp(size)).border(Og.wp(if (main) 3f else 2f), if (main) Og.colors.accent else Og.colors.foreground.copy(alpha = 0.35f), CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        Alignment.Center,
    ) { Image(painterResource(icon), null, Modifier.size(Og.wp(size * 0.42f)), colorFilter = ColorFilter.tint(Og.colors.foreground)) }
}

@Composable
private fun Sign(sign: String, label: Int, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.tilt().size(Og.wp(60)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        Alignment.Center,
    ) { BasicText(sign, style = Og.text(38f, FontWeight.Light)) }
}
