package app.oglauncher.home.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.tilt
import java.util.Locale
import kotlinx.coroutines.delay

/** Redraws once a second, and only near the end. Before that, once a minute. */
@Composable
fun Countdown(lock: RunningLock, size: Float) {
    var left by remember(lock.id) { mutableLongStateOf(lock.leftNow()) }
    LaunchedEffect(lock) {
        while (true) {
            left = lock.leftNow()
            if (left == 0L) break
            val step = if (left > SECONDS_BELOW_MS) 60_000L else 1_000L
            delay((left % step).coerceAtLeast(50))
        }
    }
    BasicText(clock(left), style = Og.text(size, FontWeight.Light, Og.colors.symbol(null)), maxLines = 1)
}

private const val SECONDS_BELOW_MS = 5 * 60_000L

/** "1h 24m" while there is plenty of time, "4:59" at the end. */
fun clock(left: Long): String {
    if (left > SECONDS_BELOW_MS) {
        val minutes = (left + 59_999) / 60_000
        return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
    }
    val seconds = (left + 999) / 1_000
    return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
}

@Composable
fun WideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, enabled: Boolean = true) {
    val colors = Og.colors
    Box(
        modifier
            .fillMaxWidth()
            .tilt(enabled)
            .clip(Og.shape)
            .then(
                when {
                    !enabled -> Modifier.background(colors.disabledTile)
                    filled -> Modifier.background(colors.accent)
                    else -> Modifier.border(Og.wp(2.5f), colors.foreground.copy(alpha = 0.7f), Og.shape)
                },
            )
            .clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick)
            .padding(Og.wp(18), Og.wp(14)),
        Alignment.Center,
    ) {
        BasicText(text, style = Og.text(22f, FontWeight.SemiBold, if (!enabled) colors.disabledText else if (filled) Color.White else colors.foreground))
    }
}
