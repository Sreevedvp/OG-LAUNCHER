package app.oglauncher.home.applist

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.Dp
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.home.R
import kotlin.math.exp
import kotlinx.coroutines.launch

/**
 * Letters down the side of the app list. Slide along them to jump: they swell and move out from
 * under the finger, and the current one shows large beside it.
 *
 * @param onLetter the letter under the finger and the finger's height in the rail, or null on release
 */
@Composable
fun LetterRail(letters: List<Char>, maxHeight: Dp, onLetter: (Char?, Float) -> Unit, onOpenGrid: () -> Unit, modifier: Modifier = Modifier) {
    if (letters.isEmpty()) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val swell = remember { Animatable(0f) }
    var finger by remember { mutableFloatStateOf(0f) }
    var current by remember { mutableStateOf<Char?>(null) }
    val report by rememberUpdatedState(onLetter)
    val slot = min(maxHeight / letters.size, Og.wp(34))
    val description = stringResource(R.string.letter_rail)

    Box(
        modifier
            .width(Og.wp(46))
            .height(slot * letters.size)
            .clearAndSetSemantics {
                contentDescription = description
                onClick { onOpenGrid(); true }
            }
            .pointerInput(letters) {
                fun update(y: Float) {
                    finger = y.coerceIn(0f, size.height - 1f)
                    val letter = letters[(finger / size.height * letters.size).toInt().coerceIn(letters.indices)]
                    if (letter != current) {
                        current = letter
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        report(letter, finger)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    update(down.position.y)
                    scope.launch { swell.animateTo(1f, tween(140, easing = MotionSpec.EaseOut)) }
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        update(change.position.y)
                    }
                    current = null
                    report(null, finger)
                    scope.launch { swell.animateTo(0f, tween(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)) }
                }
            },
    ) {
        Column {
            letters.forEachIndexed { index, letter ->
                Box(
                    Modifier.fillMaxWidth().height(slot).graphicsLayer {
                        val distance = index + 0.5f - finger / size.height
                        val wave = exp(-distance * distance / (2 * WIDTH * WIDTH)) * swell.value
                        translationX = -wave * size.width * 0.95f
                        scaleX = 1f + wave * 0.75f
                        scaleY = 1f + wave * 0.75f
                    },
                    Alignment.Center,
                ) {
                    val picked = letter == current
                    BasicText(
                        letter.toString(),
                        style = Og.text(17f, FontWeight.SemiBold, if (picked) Og.colors.symbol(null) else Og.colors.subtle),
                    )
                }
            }
        }
        current?.let { letter ->
            val size = Og.wp(76)
            val out = Og.wp(172)
            Box(
                Modifier
                    .offset { IntOffset(-out.roundToPx(), (finger - size.toPx() / 2).toInt()) }
                    .requiredSize(size)
                    .graphicsLayer { alpha = swell.value }
                    .background(Og.colors.accent, CircleShape),
                Alignment.Center,
            ) { BasicText(letter.toString(), style = Og.text(44f, FontWeight.SemiBold, Color.White)) }
        }
    }
}

/** How many neighbouring letters move along with the current one. */
private const val WIDTH = 1.9f
