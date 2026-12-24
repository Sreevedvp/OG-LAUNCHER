package app.oglauncher.home.focus

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.tilt
import app.oglauncher.core.domain.lock.EarlyExit
import app.oglauncher.home.R
import app.oglauncher.home.hub.belowCamera
import app.oglauncher.home.island.IslandWindow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Start while a lock runs: the time left and allowed apps as plain text on black, calls, and a slow way out. */
@Composable
fun LockedStart(
    lock: RunningLock,
    apps: List<AppRow>,
    scroll: ScrollState,
    /** Not null in MP3 mode. */
    player: (@Composable () -> Unit)?,
    onOpen: (AppRow) -> Unit,
    onAskExit: () -> Unit,
    onStay: () -> Unit,
    onEnd: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler { }
    LifecycleResumeEffect(Unit) {
        IslandWindow.startIsInFront = true
        onPauseOrDispose { IslandWindow.startIsInFront = false }
    }
    Column(Modifier.fillMaxSize().belowCamera().navigationBarsPadding().padding(horizontal = Og.wp(24))) {
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            BasicText(stringResource(R.string.locked_title), Modifier.padding(top = Og.wp(40)), style = Og.text(23f, color = Og.colors.subtle))
            Countdown(lock, if (player != null) 48f else 96f)
            if (lock.attempts > 0) {
                BasicText(pluralStringResource(R.plurals.attempts, lock.attempts, lock.attempts), style = Og.text(19f, color = Og.colors.subtle))
            }
            player?.invoke()
            Column(Modifier.padding(top = Og.wp(30))) { apps.forEach { app -> AllowedApp(app.label) { onOpen(app) } } }
        }
        Column(Modifier.padding(vertical = Og.wp(16)), Arrangement.spacedBy(Og.wp(12))) {
            WideButton(stringResource(R.string.emergency_call), {
                // Opens the phone app's keypad. Nothing is dialled by itself.
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, filled = true)
            if (lock.exitAsked == null) HoldButton(onAskExit) else ExitWait(lock, onStay, onEnd)
        }
    }
}

@Composable
private fun AllowedApp(name: String, onClick: () -> Unit) = BasicText(
    name,
    Modifier.fillMaxWidth().tilt().clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(vertical = Og.wp(9)),
    style = Og.text(36f, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/** Fills up while held. Letting go starts over. */
@Composable
private fun HoldButton(onHeld: () -> Unit) {
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    val colors = Og.colors
    val label = stringResource(R.string.end_early)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(Og.shape)
            .border(Og.wp(2.5f), colors.foreground.copy(alpha = 0.3f), Og.shape)
            .drawBehind { drawRect(colors.foreground.copy(alpha = 0.18f), size = Size(size.width * fill.value, size.height)) }
            .semantics {
                contentDescription = label
                // Holding is not possible with a screen reader. The minute's wait still follows.
                onClick { onHeld(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val hold = scope.launch {
                        fill.animateTo(1f, tween(EarlyExit.HOLD_MS.toInt(), easing = LinearEasing))
                        onHeld()
                    }
                    waitForUpOrCancellation()
                    hold.cancel()
                    scope.launch { fill.animateTo(0f, tween(200)) }
                }
            }
            .padding(Og.wp(18), Og.wp(14)),
        Alignment.Center,
    ) { BasicText(label, style = Og.text(20f, color = colors.subtle)) }
}

@Composable
private fun ExitWait(lock: RunningLock, onStay: () -> Unit, onEnd: () -> Unit) {
    val asked = lock.exitAsked ?: return
    var left by remember(asked) { mutableLongStateOf(EarlyExit.WAIT_MS) }
    LaunchedEffect(asked) {
        while (true) {
            left = (EarlyExit.WAIT_MS - (android.os.SystemClock.elapsedRealtime() - asked.elapsed)).coerceIn(0, EarlyExit.WAIT_MS)
            if (left == 0L) break
            delay(1_000)
        }
    }
    WideButton(stringResource(R.string.stay_locked), onStay)
    WideButton(
        if (left > 0) stringResource(R.string.end_in, clock(left)) else stringResource(R.string.end_now),
        onEnd, enabled = left == 0L,
    )
}
