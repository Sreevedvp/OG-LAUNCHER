package app.oglauncher.home.start

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import kotlin.math.abs

/** Kept free below the last tile, so the floating buttons never cover it at the end. */
val FLOATING_ROOM = 72.dp

/**
 * The buttons, floating above the lower edge. They move out of the way while someone scrolls down, and come back
 * on the way up and at either end.
 */
@Composable
fun FloatingDock(scroll: ScrollState, shown: Boolean, onLock: () -> Unit, onHub: () -> Unit, onApps: () -> Unit, modifier: Modifier = Modifier) {
    var wanted by remember { mutableStateOf(true) }
    LaunchedEffect(scroll) {
        var before = scroll.value
        snapshotFlow { scroll.value to scroll.maxValue }.collect { (now, most) ->
            val moved = now - before
            if (now <= 0 || now >= most) wanted = true else if (abs(moved) > SMALL_MOVE) wanted = moved < 0
            // Small moves add up, so a slow scroll counts too.
            if (abs(moved) > SMALL_MOVE || now <= 0 || now >= most) before = now
        }
    }
    val away by animateFloatAsState(if (wanted && shown) 0f else 1f, tween(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut), label = "dock")
    // Gone means gone: nothing invisible takes a tap.
    if (away == 1f) return
    Dock(
        onLock, onHub, onApps,
        modifier.navigationBarsPadding().padding(bottom = 16.dp).graphicsLayer {
            translationY = away * 120.dp.toPx()
            alpha = 1f - away
        },
    )
}

private const val SMALL_MOVE = 24

/** Lock mode, the hub and all apps. */
@Composable
private fun Dock(onLock: () -> Unit, onHub: () -> Unit, onApps: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.shadow(12.dp, CircleShape).background(if (Og.colors.light) Color(0xFFE2E2E6) else Color(0xFF1C1C21), CircleShape).padding(6.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        DockButton(DesignR.drawable.ic_og_lock, R.string.lock_mode, Color.White, Og.colors.accent, onLock)
        DockButton(DesignR.drawable.ic_og_hub, R.string.own_nav_bar, Og.colors.foreground, null, onHub)
        DockButton(DesignR.drawable.ic_og_arrow_right, R.string.all_apps, Og.colors.foreground, null, onApps)
    }
}

@Composable
private fun DockButton(icon: Int, label: Int, tint: Color, fill: Color?, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.tilt().size(width = 64.dp, height = 48.dp).then(if (fill != null) Modifier.background(fill, CircleShape) else Modifier)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { Image(painterResource(icon), null, Modifier.size(23.dp), colorFilter = ColorFilter.tint(tint)) }
}

/** Takes the place of the buttons while Start is being changed. */
@Composable
fun AddWidget(shown: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val away by animateFloatAsState(if (shown) 0f else 1f, tween(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut), label = "add widget")
    if (away == 1f) return
    Box(
        modifier.navigationBarsPadding().padding(bottom = 16.dp)
            .graphicsLayer {
                translationY = away * 120.dp.toPx()
                alpha = 1f - away
            }
            .tilt().shadow(12.dp, CircleShape).background(Og.colors.accent, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 17.dp),
    ) { BasicText("+ " + stringResource(R.string.add_widget), style = Og.text(21f, FontWeight.SemiBold, Color.White)) }
}
