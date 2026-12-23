package app.oglauncher.core.design

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp

/** The twenty Windows Phone accent colours. */
enum class Accent(val color: Color) {
    Lime(Color(0xFFA4C400)), Green(Color(0xFF60A917)), Emerald(Color(0xFF008A00)), Teal(Color(0xFF00ABA9)),
    Cyan(Color(0xFF1BA1E2)), Cobalt(Color(0xFF0050EF)), Indigo(Color(0xFF6A00FF)), Violet(Color(0xFFAA00FF)),
    Pink(Color(0xFFF472D0)), Magenta(Color(0xFFD80073)), Crimson(Color(0xFFA20025)), Red(Color(0xFFE51400)),
    Orange(Color(0xFFFA6800)), Amber(Color(0xFFF0A30A)), Yellow(Color(0xFFE3C800)), Brown(Color(0xFF825A2C)),
    Olive(Color(0xFF6D8764)), Steel(Color(0xFF647687)), Mauve(Color(0xFF76608A)), Taupe(Color(0xFF87794E));

    companion object {
        val Default = Cobalt
        fun named(name: String?): Accent = entries.firstOrNull { it.name == name } ?: Default
    }
}

@Immutable
data class OgColors(val accent: Color, val light: Boolean) {
    val background = if (light) Color.White else Color.Black
    val foreground = if (light) Color.Black else Color.White
    val subtle = foreground.copy(alpha = 0.6f)
    val disabledTile = if (light) Color(0xFFDDDDDD) else Color(0xFF1F1F1F)
    val disabledText = if (light) Color(0xFF999999) else Color(0xFF666666)
}

val Selawik = FontFamily(
    Font(R.font.selawik_light, FontWeight.Light),
    Font(R.font.selawik_semilight, FontWeight(350)),
    Font(R.font.selawik_regular, FontWeight.Normal),
    Font(R.font.selawik_semibold, FontWeight.SemiBold),
    Font(R.font.selawik_bold, FontWeight.Bold),
)
val SemiLight = FontWeight(350)

private val LocalColors = staticCompositionLocalOf { OgColors(Accent.Default.color, light = false) }
private val LocalUnit = staticCompositionLocalOf { 1.dp }

object Og {
    val colors: OgColors @Composable get() = LocalColors.current

    /** Converts a length on Windows Phone's 480-unit-wide canvas to this screen. */
    @Composable
    fun wp(units: Float): Dp = LocalUnit.current * units

    @Composable
    fun wp(units: Int): Dp = wp(units.toFloat())

    /** Same canvas, but follows the user's font size setting. */
    @Composable
    fun wpText(units: Float): TextUnit = (LocalUnit.current.value * units).sp

    @Composable
    fun text(units: Float, weight: FontWeight = SemiLight, color: Color = colors.foreground) =
        TextStyle(color = color, fontSize = wpText(units), fontWeight = weight, fontFamily = Selawik)
}

@Composable
fun OgTheme(accent: Accent, light: Boolean, content: @Composable () -> Unit) {
    BoxWithConstraints {
        // Beyond a large phone, tiles stop growing.
        val unit = min(maxWidth, 600.dp) / 480
        CompositionLocalProvider(
            LocalColors provides OgColors(accent.color, light),
            LocalUnit provides unit,
            // Android's glow and stretch have no place here.
            LocalOverscrollFactory provides null,
            content = content,
        )
    }
}
