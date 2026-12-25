package app.oglauncher.home.art

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import app.oglauncher.core.data.SystemApps
import app.oglauncher.core.data.SystemRole
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.BlockColors
import app.oglauncher.core.design.R
import app.oglauncher.core.domain.icons.GlyphMaker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How an app is drawn on a tile. [color] null means the user's accent. */
sealed interface AppArt {
    val color: Color?

    /** The solid colour behind it on Start. */
    val block: Color

    /** One of our own white symbols, for everyday apps. */
    data class Symbol(@param:DrawableRes val id: Int, override val block: Color) : AppArt {
        override val color: Color? = null
    }

    /** The app's own single-colour icon, drawn white. */
    data class Glyph(val image: ImageBitmap, override val color: Color?, override val block: Color) : AppArt

    /** Full-bleed colour artwork, as third-party tiles had. */
    data class Picture(val image: ImageBitmap, override val block: Color) : AppArt {
        override val color: Color? = null
    }

    /** An old-style icon that does not fill its square. */
    data class Icon(val image: ImageBitmap, override val block: Color) : AppArt {
        override val color: Color? = null
    }
}

@Singleton
class AppArtLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val systemApps: SystemApps,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val cache = LruCache<String, AppArt>(150)

    @Volatile
    private var roles: Map<String, SystemRole>? = null

    private fun cacheKey(app: AppRow) = app.key

    fun cached(app: AppRow): AppArt? = cache[cacheKey(app)]

    /** Call when apps change, so updated icons and new default apps show up. */
    fun refresh() {
        roles = null
        cache.evictAll()
    }

    suspend fun load(app: AppRow): AppArt? = if (app.packageName.isEmpty()) null else cached(app) ?: withContext(Dispatchers.Default) {
        runCatching { create(app) }.getOrNull()?.also { cache.put(cacheKey(app), it) }
    }

    private fun create(app: AppRow): AppArt? {
        val known = roles ?: systemApps.roles().also { roles = it }
        known[app.packageName]?.let { return AppArt.Symbol(symbolFor(it), blockFor(it)) }
        ownSymbols[app.label.lowercase().filter { it.isLetterOrDigit() }]?.let { return it }
        val block = BlockColors.forName(app.key)

        val component = ComponentName(app.packageName, app.activityName)
        val icon = launcherApps.getActivityList(app.packageName, Process.myUserHandle())
            .firstOrNull { it.componentName == component }
            ?.getIcon(0) ?: return null
        if (icon !is AdaptiveIconDrawable) return themed(draw(icon, GLYPH_PX, 1f), null, block)

        val mono = if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null
        if (mono != null) {
            trim(draw(mono, GLYPH_PX, 1f))?.let {
                val brand = icon.background?.let(::brandColor)?.let { Color(GlyphMaker.deepen(it.toArgb())) }
                return AppArt.Glyph(it.asImageBitmap(), brand, brand ?: block)
            }
        }
        val plate = icon.background?.let { draw(it, GLYPH_PX, 108f / 72f) }
        val whole = plate?.copy(Bitmap.Config.ARGB_8888, true) ?: Bitmap.createBitmap(GLYPH_PX, GLYPH_PX, Bitmap.Config.ARGB_8888)
        // Logos are made for round icons. On a square they may be a little smaller, so none is cut off.
        icon.foreground?.let { drawInto(Canvas(whole), it, GLYPH_PX, 1.22f) }
        return themed(whole, plate, block)
    }

    /** Any other logo, made into a white symbol on a block of its own colour, like the rest of Start. */
    private fun themed(icon: Bitmap, plate: Bitmap?, block: Color): AppArt {
        val glyph = GlyphMaker.make(icon.pixels(), plate?.pixels(), icon.width)
        val white = Bitmap.createBitmap(glyph.pixels, icon.width, icon.height, Bitmap.Config.ARGB_8888)
        val own = glyph.block?.let { Color(it) }
        return AppArt.Glyph((trim(white) ?: white).asImageBitmap(), own, own ?: block)
    }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    @DrawableRes
    private fun symbolFor(role: SystemRole): Int = when (role) {
        SystemRole.PHONE -> R.drawable.ic_og_call
        SystemRole.MESSAGES -> R.drawable.ic_og_chat
        SystemRole.PEOPLE -> R.drawable.ic_og_people
        SystemRole.CALENDAR -> R.drawable.ic_og_calendar_ltr
        SystemRole.PHOTOS -> R.drawable.ic_og_image
        SystemRole.CAMERA -> R.drawable.ic_og_camera
        SystemRole.MAIL -> R.drawable.ic_og_mail
        SystemRole.SETTINGS -> R.drawable.ic_og_settings
        SystemRole.CLOCK -> R.drawable.ic_og_clock_alarm
        SystemRole.CALCULATOR -> R.drawable.ic_og_calculator
        SystemRole.FILES -> R.drawable.ic_og_folder
        SystemRole.BROWSER -> R.drawable.ic_og_globe
        SystemRole.STORE -> R.drawable.ic_og_store
        SystemRole.MAPS -> R.drawable.ic_og_map
        SystemRole.MUSIC -> R.drawable.ic_og_music
    }

    private fun blockFor(role: SystemRole): Color = when (role) {
        SystemRole.PHONE -> BlockColors.Green
        SystemRole.MESSAGES -> BlockColors.Blue
        SystemRole.PEOPLE -> BlockColors.Orange
        SystemRole.CALENDAR -> BlockColors.Red
        SystemRole.PHOTOS -> BlockColors.Violet
        SystemRole.CAMERA -> BlockColors.Slate
        SystemRole.MAIL -> BlockColors.Sky
        SystemRole.SETTINGS -> BlockColors.Slate
        SystemRole.CLOCK -> BlockColors.Indigo
        SystemRole.CALCULATOR -> BlockColors.Amber
        SystemRole.FILES -> BlockColors.Amber
        SystemRole.BROWSER -> BlockColors.Teal
        SystemRole.STORE -> BlockColors.Emerald
        SystemRole.MAPS -> BlockColors.Green
        SystemRole.MUSIC -> BlockColors.Pink
    }

    private fun draw(drawable: Drawable, px: Int, scale: Float): Bitmap =
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { drawInto(Canvas(it), drawable, px, scale) }

    private fun drawInto(canvas: Canvas, drawable: Drawable, px: Int, scale: Float) {
        val extra = ((px * scale - px) / 2).toInt()
        drawable.setBounds(-extra, -extra, px + extra, px + extra)
        drawable.draw(canvas)
    }

    /** Cuts away empty space so every symbol can be drawn the same size. */
    private fun trim(source: Bitmap): Bitmap? {
        val width = source.width
        val pixels = IntArray(width * source.height)
        source.getPixels(pixels, 0, width, 0, 0, width, source.height)
        var left = width
        var top = source.height
        var right = -1
        var bottom = -1
        pixels.forEachIndexed { index, pixel ->
            if (AndroidColor.alpha(pixel) > 24) {
                val x = index % width
                val y = index / width
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (right < left || bottom < top) return null
        return Bitmap.createBitmap(source, left, top, right - left + 1, bottom - top + 1)
    }

    /** A strong background colour becomes the tile colour. White and grey fall back to the accent. */
    private fun brandColor(background: Drawable): Color? {
        val sample = draw(background, 8, 1f)
        var r = 0
        var g = 0
        var b = 0
        for (x in 0 until 8) for (y in 0 until 8) {
            val pixel = sample.getPixel(x, y)
            if (AndroidColor.alpha(pixel) < 200) return null
            r += AndroidColor.red(pixel)
            g += AndroidColor.green(pixel)
            b += AndroidColor.blue(pixel)
        }
        val average = AndroidColor.rgb(r / 64, g / 64, b / 64)
        val hsv = FloatArray(3).also { AndroidColor.colorToHSV(average, it) }
        return when {
            hsv[2] < 0.2f -> Color(0xFF1F1F1F)
            hsv[1] > 0.4f -> Color(average)
            else -> null
        }
    }

    private companion object {
        /** Drawn by us for apps whose own logo does not work as a symbol. By name, letters and digits only. */
        val ownSymbols = mapOf("supermoney" to AppArt.Symbol(R.drawable.ic_og_rupee, BlockColors.Violet))

        const val GLYPH_PX = 432
    }
}

val LocalAppArt = staticCompositionLocalOf<AppArtLoader> { error("No art loader") }

@Composable
fun rememberAppArt(app: AppRow): AppArt? {
    val loader = LocalAppArt.current
    val art by produceState(loader.cached(app), app) { value = loader.load(app) }
    return art
}
