package app.oglauncher.home.island

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.design.Selawik
import app.oglauncher.home.R
import app.oglauncher.home.focus.clock
import app.oglauncher.home.focus.leftNow
import kotlinx.coroutines.delay

/** Room for the opened island, so the window around it never has to move while it grows. */
object IslandSize {
    val OpenWidth = 330.dp
    val OpenHeight = 158.dp
    val Side = 62.dp
}

/**
 * The time left in a lock, as a black pill around the camera. Tapping it opens it.
 * Always black, in light mode too, so it melts into the camera hole and lights few pixels.
 *
 * @param camera width to keep clear in the middle, zero when there is no camera there
 */
@Composable
fun Island(lock: RunningLock, accent: Color, camera: Dp, height: Dp, open: Boolean, onToggle: () -> Unit, onStart: () -> Unit) {
    val left = rememberLeft(lock)
    val bounce = spring<Dp>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    val width by animateDpAsState(if (open) IslandSize.OpenWidth else IslandSize.Side * 2 + camera.coerceAtLeast(6.dp), bounce, label = "width")
    val tall by animateDpAsState(if (open) IslandSize.OpenHeight else height, bounce, label = "height")
    val opened by animateFloatAsState(if (open) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "open")
    val shape = RoundedCornerShape((tall / 2).coerceAtMost(32.dp))
    val passed = 1f - (left.toFloat() / lock.durationMs).coerceIn(0f, 1f)
    val description = stringResource(R.string.island_description, clock(left))

    Box(
        Modifier
            .size(width, tall)
            .clip(shape)
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onToggle),
        Alignment.Center,
    ) {
        if (opened < 0.99f) {
            Row(
                Modifier.fillMaxSize().graphicsLayer { alpha = 1f - opened }.clearAndSetSemantics {
                    contentDescription = description
                    onClick { onToggle(); true }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(IslandSize.Side), Alignment.Center) { Ring(passed, accent, Modifier.size(height * 0.5f)) }
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(IslandSize.Side), Alignment.Center) { Label(clock(left), 14f, accent) }
            }
        }
        if (opened > 0.01f) {
            Column(
                Modifier.size(IslandSize.OpenWidth, IslandSize.OpenHeight).graphicsLayer { alpha = opened }.padding(start = 22.dp, end = 22.dp, top = height + 6.dp, bottom = 16.dp),
                Arrangement.SpaceBetween,
            ) {
                // The line above belongs to the camera and Android's status icons.
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Label(stringResource(R.string.focus_label), 14f, Color.White.copy(alpha = 0.6f))
                    Label(stringResource(R.string.island_of, clock(lock.durationMs)), 14f, Color.White.copy(alpha = 0.6f))
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    BasicText(clock(left), style = TextStyle(accent, 40.sp, FontWeight.Light, fontFamily = Selawik), maxLines = 1)
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(accent).clickable(onClick = onStart).padding(horizontal = 18.dp, vertical = 9.dp),
                    ) { Label(stringResource(R.string.back_to_start), 14f, Color.White) }
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.16f))) {
                    Box(Modifier.fillMaxWidth(passed.coerceAtLeast(0.01f)).height(5.dp).background(accent))
                }
            }
        }
    }
}

@Composable
private fun Label(text: String, size: Float, color: Color) =
    BasicText(text, style = TextStyle(color, size.sp, FontWeight.SemiBold, fontFamily = Selawik), maxLines = 1, softWrap = false)

@Composable
private fun Ring(passed: Float, color: Color, modifier: Modifier) = Canvas(modifier) {
    val line = Stroke(size.width * 0.17f, cap = StrokeCap.Round)
    drawArc(color.copy(alpha = 0.28f), 0f, 360f, useCenter = false, style = line)
    drawArc(color, -90f, 360f * (1f - passed), useCenter = false, style = line)
}

/** Changes once a minute, and once a second only in the last five minutes. */
@Composable
private fun rememberLeft(lock: RunningLock): Long {
    var left by remember(lock.id) { mutableLongStateOf(lock.leftNow()) }
    LaunchedEffect(lock) {
        while (true) {
            left = lock.leftNow()
            if (left == 0L) break
            delay((left % if (left > 5 * 60_000L) 60_000L else 1_000L).coerceAtLeast(50))
        }
    }
    return left
}
