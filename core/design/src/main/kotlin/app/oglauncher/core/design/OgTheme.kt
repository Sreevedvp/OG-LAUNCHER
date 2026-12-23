package app.oglauncher.core.design

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp

/** Four colours of our own, then the classic twenty. */
enum class Accent(val color: Color) {
    Ember(Color(0xFFF4512C)), Iris(Color(0xFF5B4BFF)), Lagoon(Color(0xFF079992)), Ink(Color(0xFF3A3F4B)),
    Lime(Color(0xFFA4C400)), Green(Color(0xFF60A917)), Emerald(Color(0xFF008A00)), Teal(Color(0xFF00ABA9)),
    Cyan(Color(0xFF1BA1E2)), Cobalt(Color(0xFF0050EF)), Indigo(Color(0xFF6A00FF)), Violet(Color(0xFFAA00FF)),
    Pink(Color(0xFFF472D0)), Magenta(Color(0xFFD80073)), Crimson(Color(0xFFA20025)), Red(Color(0xFFE51400)),
    Orange(Color(0xFFFA6800)), Amber(Color(0xFFF0A30A)), Yellow(Color(0xFFE3C800)), Brown(Color(0xFF825A2C)),
    Olive(Color(0xFF6D8764)), Steel(Color(0xFF647687)), Mauve(Color(0xFF76608A)), Taupe(Color(0xFF87794E));

    companion object {
        val Default = Ember
        fun named(name: String?): Accent = entries.firstOrNull { it.name == name } ?: Default
    }
}

enum class TileStyle {
    /** Each block its own solid colour. */
    COLOUR,

    /** Nearly black, with coloured symbols. Uses the least battery. */
    DARK,

    /** All blocks in the accent colour. */
    ACCENT;

    companion object {
        fun named(name: String?): TileStyle = entries.firstOrNull { it.name == name } ?: COLOUR
    }
}

@Immutable
data class OgColors(val accent: Color, val light: Boolean, val soft: Boolean = true, val style: TileStyle = TileStyle.COLOUR, val inBlock: Boolean = false) {
    val background = if (light) Color.White else Color.Black
    val foreground = if (light) Color.Black else Color.White
    val subtle = foreground.copy(alpha = 0.6f)

    /** Quiet surface for lists and panels, in every style. */
    val tile = if (light) Color(0xFFEDEDF0) else Color(0xFF17171B)

    /** The solid colour of a block on Start whose own colour is [own]. */
    fun block(own: Color?): Color = when (style) {
        TileStyle.COLOUR -> own ?: accent
        TileStyle.ACCENT -> accent
        TileStyle.DARK -> tile
    }

    /** Text on a tile, and on its quieter lines. */
    val onTile = if (inBlock) Color.White else foreground.copy(alpha = 0.92f)
    val onTileSubtle = if (inBlock) Color.White.copy(alpha = 0.8f) else foreground.copy(alpha = 0.55f)

    /** The colour of a symbol whose app has [own] as its colour. */
    fun symbol(own: Color?): Color {
        if (inBlock) return Color.White
        val color = own ?: accent
        // Near-black brands would vanish on a dark tile.
        if (color.luminance() < 0.03f) return if (light) color else onTile
        return if (light) lerp(color, Color.Black, 0.1f) else lerp(color, Color.White, 0.12f)
    }
    val disabledTile = if (light) Color(0xFFE4E4E6) else Color(0xFF0A0A0C)
    val disabledText = if (light) Color(0xFFA5A5A5) else Color(0xFF4A4A4E)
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

    /** Soft corners are our look; square is the classic one. */
    val shape: Shape @Composable get() = if (colors.soft) RoundedCornerShape(wp(9)) else RectangleShape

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
fun OgTheme(accent: Accent, light: Boolean, soft: Boolean, style: TileStyle, content: @Composable () -> Unit) {
    BoxWithConstraints {
        // Beyond a large phone, tiles stop growing.
        val unit = min(maxWidth, 600.dp) / 480
        CompositionLocalProvider(
            LocalColors provides OgColors(accent.color, light, soft, style),
            LocalUnit provides unit,
            // Android's glow and stretch have no place here.
            LocalOverscrollFactory provides null,
            content = content,
        )
    }
}

/** A quiet surface for lists and panels. */
@Composable
fun Modifier.tileSurface(): Modifier = clip(Og.shape).background(Og.colors.tile)

/** A solid block of colour, as on Start. Put its content inside [OnBlock]. */
@Composable
fun Modifier.block(own: Color?): Modifier = clip(Og.shape).background(Og.colors.block(own))

/** Makes text and symbols white where the block behind them is coloured. */
@Composable
fun OnBlock(content: @Composable () -> Unit) {
    val colors = LocalColors.current
    CompositionLocalProvider(LocalColors provides colors.copy(inBlock = colors.style != TileStyle.DARK), content = content)
}

/** Solid colours that sit well side by side and carry white symbols. */
object BlockColors {
    val Green = Color(0xFF1E8E3E)
    val Blue = Color(0xFF2563EB)
    val Orange = Color(0xFFE8590C)
    val Red = Color(0xFFD6293E)
    val Teal = Color(0xFF0B8F8A)
    val Violet = Color(0xFF7C3AED)
    val Pink = Color(0xFFD6337C)
    val Amber = Color(0xFFC77700)
    val Slate = Color(0xFF475569)
    val Indigo = Color(0xFF4F46E5)
    val Emerald = Color(0xFF0E9F6E)
    val Sky = Color(0xFF0E86C7)
    private val all = listOf(Green, Blue, Orange, Red, Teal, Violet, Pink, Amber, Indigo, Emerald, Sky)

    /** Always the same colour for the same app. */
    fun forName(name: String): Color = all[Math.floorMod(name.hashCode(), all.size)]
}
