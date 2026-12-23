package app.oglauncher.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.oglauncher.core.domain.motion.ExponentialEase
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Timings read from Microsoft's Windows Phone Toolkit. Values marked "tuned" are ours. */
object MotionSpec {
    private val curve = ExponentialEase(6.0)
    val EaseIn = Easing(curve::easeIn)
    val EaseOut = Easing(curve::easeOut)

    const val TURN_IN_MS = 350
    const val TURN_OUT_MS = 250
    const val TURN_ANGLE = 50f
    const val TURN_STAGGER_MS = 50
    /** Tuned: keeps opening an app quick on a full screen. */
    const val TURN_MAX_STAGGER_MS = 200

    const val TILT_MAX_DEGREES = 17.19f
    const val TILT_SINK = 0.025f
    const val TILT_HOLD_MS = 200L
    const val TILT_RETURN_MS = 100

    const val SWIVEL_ANGLE = 45f
    const val MOVE_MS = 250

    const val FLIP_MS = 850
    const val PHOTO_MS = 6_000
}

/** Leans the element towards the finger. Never takes the touch, so taps and scrolling still work. */
fun Modifier.tilt(enabled: Boolean = true): Modifier = composed {
    // Stays attached when switched off: removing it would cut short a gesture already under way.
    val isEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    val amount = remember { Animatable(0f) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            fun toUnit(p: Offset) = Offset(
                (p.x / size.width * 2 - 1).coerceIn(-1f, 1f),
                (p.y / size.height * 2 - 1).coerceIn(-1f, 1f),
            )
            if (!isEnabled) return@awaitEachGesture
            touch = toUnit(down.position)
            scope.launch { amount.snapTo(1f) }
            var scrolled = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (change.isConsumed) {
                    scrolled = true
                    break
                }
                touch = toUnit(change.position)
            }
            scope.launch {
                if (!scrolled) delay(MotionSpec.TILT_HOLD_MS)
                amount.animateTo(0f, tween(MotionSpec.TILT_RETURN_MS, easing = LinearEasing))
            }
        }
    }.graphicsLayer {
        val strength = if (isEnabled) amount.value else 0f
        if (strength == 0f) return@graphicsLayer
        val reach = (abs(touch.x) + abs(touch.y)).coerceAtMost(1f)
        val total = (abs(touch.x) + abs(touch.y)).coerceAtLeast(0.001f)
        val angle = MotionSpec.TILT_MAX_DEGREES * reach * strength
        rotationY = angle * touch.x / total
        rotationX = -angle * touch.y / total
        val sink = 1f - MotionSpec.TILT_SINK * (1f - reach) * strength
        scaleX = sink
        scaleY = sink
        cameraDistance = 12f
    }
}

/**
 * The feathered turnstile: items swing around the left edge of the screen one after another.
 * Reads its clock only while drawing, so nothing is laid out again during the animation.
 */
@Stable
class Turnstile {
    private val clock = Animatable(0f)
    private var leaving by mutableStateOf(false)
    private var lastOut by mutableStateOf<Any?>(null)
    var isAway by mutableStateOf(false)
        private set

    /** [tapped] leaves last, as on the phone. */
    suspend fun leave(tapped: Any?) {
        lastOut = tapped
        leaving = true
        isAway = true
        play(MotionSpec.TURN_OUT_MS)
    }

    suspend fun arrive() {
        leaving = false
        isAway = true
        play(MotionSpec.TURN_IN_MS)
        isAway = false
    }

    fun reset() {
        isAway = false
    }

    private suspend fun play(itemMs: Int) {
        val total = itemMs + MotionSpec.TURN_MAX_STAGGER_MS
        clock.snapTo(0f)
        clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
    }

    /** [rank] is the item's row on screen. Returns degrees and opacity. */
    internal fun frame(key: Any, rank: Int): Pair<Float, Float> {
        if (!isAway) return 0f to 1f
        val order = (rank.coerceAtLeast(0) * MotionSpec.TURN_STAGGER_MS).coerceAtMost(MotionSpec.TURN_MAX_STAGGER_MS)
        val delay = if (leaving && key == lastOut) MotionSpec.TURN_MAX_STAGGER_MS else order
        return if (leaving) {
            val t = ((clock.value - delay) / MotionSpec.TURN_OUT_MS).coerceIn(0f, 1f)
            MotionSpec.TURN_ANGLE * MotionSpec.EaseIn.transform(t) to if (t >= 1f) 0f else 1f
        } else {
            val t = ((clock.value - delay) / MotionSpec.TURN_IN_MS).coerceIn(0f, 1f)
            MotionSpec.TURN_ANGLE * (1 - MotionSpec.EaseOut.transform(t)) to if (t <= 0f) 0f else 1f
        }
    }
}

/** [leftPx] is the item's distance from the left edge of the screen, where the hinge sits. */
fun Modifier.turnstile(state: Turnstile, key: Any, rank: () -> Int, leftPx: Float): Modifier = graphicsLayer {
    val (degrees, opacity) = state.frame(key, rank())
    alpha = opacity
    if (degrees != 0f) {
        transformOrigin = TransformOrigin(if (size.width > 0) -leftPx / size.width else 0f, 0.5f)
        rotationY = -degrees
        cameraDistance = 20f
    }
}
