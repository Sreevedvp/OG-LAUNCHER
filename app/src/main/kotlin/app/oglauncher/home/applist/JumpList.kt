package app.oglauncher.home.applist

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.design.tilt
import app.oglauncher.core.domain.apps.AppIndex

private const val COLUMNS = 4

/** The full-screen grid of letters. Letters without apps are greyed out. */
@Composable
fun JumpList(visible: Boolean, available: Set<Char>, onPick: (Char) -> Unit, onDismiss: () -> Unit) {
    val open by animateFloatAsState(
        if (visible) 1f else 0f,
        tween(if (visible) MotionSpec.TURN_IN_MS else MotionSpec.TURN_OUT_MS, easing = MotionSpec.EaseOut),
        label = "jump list",
    )
    if (open == 0f && !visible) return

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = open }
            .background(Og.colors.background.copy(alpha = 0.92f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss)
            .systemBarsPadding(),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Og.wp(24), Og.wp(12)),
            verticalArrangement = Arrangement.spacedBy(Og.wp(12)),
        ) {
            AppIndex.allLetters.chunked(COLUMNS).forEach { letters ->
                Row(
                    Modifier.graphicsLayer {
                        rotationX = -MotionSpec.SWIVEL_ANGLE * 2 * (1 - open)
                        cameraDistance = 12f
                    },
                    horizontalArrangement = Arrangement.spacedBy(Og.wp(12)),
                ) {
                    letters.forEach { letter -> LetterTile(letter, letter in available) { onPick(letter) } }
                }
            }
        }
    }
}

@Composable
private fun LetterTile(letter: Char, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .tilt(enabled)
            .size(Og.wp(99))
            .then(if (enabled) Modifier.tileSurface(Og.colors.accent) else Modifier.background(Og.colors.disabledTile, Og.shape))
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
    ) {
        BasicText(
            letter.toString(),
            Modifier.align(Alignment.BottomStart).padding(start = Og.wp(11), bottom = Og.wp(2)),
            style = Og.text(48f, color = if (enabled) Color.White else Og.colors.disabledText),
        )
    }
}
