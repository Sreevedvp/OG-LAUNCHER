package app.oglauncher.home.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import kotlinx.coroutines.delay

private const val STAYS_MS = 5_000L

/** Calls [onReveal] when a finger moves up from the bottom edge. Only watches; scrolling still works. */
fun Modifier.revealFromBottom(enabled: Boolean, onReveal: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.y < size.height - 40.dp.toPx()) return@awaitEachGesture
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            if (down.position.y - change.position.y > 24.dp.toPx()) {
                onReveal()
                break
            }
        }
    }
}

/** Back, Start and Search, sliding up from below and leaving again by itself. */
@Composable
fun OgNavBar(visible: Boolean, onHide: () -> Unit, onBack: () -> Unit, onStart: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(visible) {
        if (visible) {
            delay(STAYS_MS)
            onHide()
        }
    }
    AnimatedVisibility(
        visible, modifier,
        enter = slideInVertically(tween(MotionSpec.TURN_IN_MS, easing = MotionSpec.EaseOut)) { it },
        exit = slideOutVertically(tween(MotionSpec.TURN_OUT_MS, easing = MotionSpec.EaseIn)) { it },
    ) {
        Row(
            Modifier.fillMaxWidth().background(if (Og.colors.light) Color(0xFFEDEDED) else Color(0xFF141414)).padding(bottom = 14.dp).height(54.dp),
            Arrangement.SpaceEvenly, Alignment.CenterVertically,
        ) {
            NavButton(DesignR.drawable.ic_og_chevron_down, R.string.nav_hide, onHide)
            NavButton(DesignR.drawable.ic_og_arrow_left, R.string.nav_back, onBack)
            NavButton(DesignR.drawable.ic_og_mark, R.string.nav_start, onStart, Og.colors.accent)
            NavButton(DesignR.drawable.ic_og_search, R.string.search, onSearch)
        }
    }
}

@Composable
private fun NavButton(icon: Int, label: Int, onClick: () -> Unit, tint: Color = Og.colors.foreground) {
    val description = stringResource(label)
    Box(
        Modifier
            .size(56.dp)
            .tilt()
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { Image(painterResource(icon), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint)) }
}
