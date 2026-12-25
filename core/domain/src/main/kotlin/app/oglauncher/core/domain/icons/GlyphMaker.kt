package app.oglauncher.core.domain.icons

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** @property pixels white, with the logo in the alpha channel
 *  @property block a colour from the icon that white stands out on, or null if it has none */
class Glyph(val pixels: IntArray, val block: Int?)

/**
 * Turns any colourful app icon into one white symbol. What differs from the icon's background is the logo; how
 * much it differs decides how white it gets, so details inside a logo survive. Colours are ARGB, as on Android.
 */
object GlyphMaker {
    private const val OPAQUE = 128
    private val usable = 0.015f..0.68f

    /**
     * @param icon the whole icon as it looks
     * @param background only its background layer, if the icon has layers
     */
    fun make(icon: IntArray, background: IntArray?, width: Int): Glyph {
        val opaque = icon.count { alpha(it) >= OPAQUE }.toFloat() / icon.size
        val edge = edgeColour(icon, width)
        val layered = background?.takeIf { layer -> layer.all { alpha(it) >= OPAQUE } }

        val found = sequence {
            if (layered != null) yield(differences(icon) { layered[it] })
            // A logo without a plate behind it: the shape itself, with white parts left open.
            if (opaque < 0.55f) {
                yield(differences(icon) { WHITE })
                yield(FloatArray(icon.size) { alpha(icon[it]) / 255f })
            }
            if (edge != null) yield(differences(icon) { edge })
        }.firstOrNull { it.average().toFloat() in usable } ?: brightness(icon)

        val inner = insidePlate(icon, found, width)
        val alphas = inner?.first ?: found
        val plate = inner?.second ?: layered?.let(::mean) ?: edge
        return Glyph(IntArray(icon.size) { ((alphas[it] * 255).toInt() shl 24) or 0xFFFFFF }, plate?.takeIf(::isColourful)?.let(::deepen) ?: mainColour(icon, alphas)?.let(::deepen))
    }

    /**
     * Some logos sit on a coloured plate that itself sits on a white one. Then all that was found is a filled
     * square, and the logo is what differs from that. Null if it is not such a square.
     */
    private fun insidePlate(icon: IntArray, alphas: FloatArray, width: Int): Pair<FloatArray, Int>? {
        val height = icon.size / width
        val strong = alphas.indices.filter { alphas[it] > 0.5f }
        if (strong.isEmpty()) return null
        val left = strong.minOf { it % width }
        val right = strong.maxOf { it % width }
        val top = strong.minOf { it / width }
        val bottom = strong.maxOf { it / width }
        val across = right - left + 1
        val down = bottom - top + 1
        if (across < width * 0.45f || down < height * 0.45f || across > down * 1.4f || down > across * 1.4f) return null
        if (strong.size < across * down * 0.72f) return null
        // Its outline must be filled all the way round, corners aside. A bold letter or a round logo is not a plate.
        val middle = (0.2f..0.8f)
        fun filled(count: Int, at: (Int) -> Int) = (0 until count).filter { it.toFloat() / count in middle }.let { spots -> spots.count { alphas[at(it)] > 0.5f } >= spots.size * 0.92f }
        val inX = across / 25 + 1
        val inY = down / 25 + 1
        val isPlate = filled(across) { (top + inY) * width + left + it } && filled(across) { (bottom - inY) * width + left + it } &&
            filled(down) { (top + it) * width + left + inX } && filled(down) { (top + it) * width + right - inX }
        if (!isPlate) return null

        // Rounded corners would count as different from the plate, so a margin is left out.
        val marginX = across / 9
        val marginY = down / 9
        val part = IntArray(icon.size) { index ->
            if (index % width in left + marginX..right - marginX && index / width in top + marginY..bottom - marginY) icon[index] else 0
        }
        val colour = edgeColour(part, width) ?: return null
        val logo = differences(part) { colour }
        return if (logo.average() * icon.size / (across * down) in 0.02..0.7) logo to colour else null
    }

    /** Darkens a colour until white can be read on it. */
    fun deepen(colour: Int): Int {
        var r = red(colour).toFloat()
        var g = green(colour).toFloat()
        var b = blue(colour).toFloat()
        while (0.299f * r + 0.587f * g + 0.114f * b > 140f) {
            r *= 0.94f
            g *= 0.94f
            b *= 0.94f
        }
        return rgb(r.toInt(), g.toInt(), b.toInt())
    }

    fun isColourful(colour: Int): Boolean {
        val high = max(red(colour), max(green(colour), blue(colour)))
        val low = min(red(colour), min(green(colour), blue(colour)))
        return high > 50 && (high - low).toFloat() / high > 0.35f
    }

    private inline fun differences(icon: IntArray, reference: (Int) -> Int): FloatArray {
        val far = FloatArray(icon.size) { if (alpha(icon[it]) < 16) 0f else distance(icon[it], reference(it)) }
        // The strongest differences count as fully white. A few stray pixels must not decide that.
        val strong = far.filter { it > 20f }.sorted()
        if (strong.isEmpty()) return FloatArray(icon.size)
        val most = strong[(strong.size * 0.9f).toInt().coerceAtMost(strong.lastIndex)]
        return FloatArray(icon.size) { ((far[it] / most - 0.16f) / 0.44f).coerceIn(0f, 1f) * alpha(icon[it]) / 255f }
    }

    /** For photos and game art, where nothing is background: a picture in shades of white. */
    private fun brightness(icon: IntArray): FloatArray {
        val light = FloatArray(icon.size) { 0.299f * red(icon[it]) + 0.587f * green(icon[it]) + 0.114f * blue(icon[it]) }
        val sorted = light.filterIndexed { index, _ -> alpha(icon[index]) >= OPAQUE }.sorted()
        if (sorted.isEmpty()) return FloatArray(icon.size)
        val low = sorted[sorted.size / 10]
        val span = (sorted[sorted.size * 9 / 10] - low).coerceAtLeast(1f)
        return FloatArray(icon.size) { (((light[it] - low) / span).coerceIn(0f, 1f) * 0.92f) * alpha(icon[it]) / 255f }
    }

    /** The most common colour just inside the outline. */
    private fun edgeColour(icon: IntArray, width: Int): Int? {
        val height = icon.size / width
        val band = (width * 0.07f).toInt().coerceAtLeast(1)
        val seen = HashMap<Int, IntArray>()
        for (y in 0 until height) {
            val row = y * width
            val first = (0 until width).firstOrNull { alpha(icon[row + it]) >= OPAQUE } ?: continue
            val last = (width - 1 downTo 0).first { alpha(icon[row + it]) >= OPAQUE }
            for (x in (first + 2..first + 2 + band) + (last - 2 - band..last - 2)) {
                val pixel = icon.getOrNull(row + x.coerceIn(0, width - 1)) ?: continue
                if (alpha(pixel) < OPAQUE) continue
                val sum = seen.getOrPut((red(pixel) shr 5 shl 6) or (green(pixel) shr 5 shl 3) or (blue(pixel) shr 5)) { IntArray(4) }
                sum[0]++
                sum[1] += red(pixel)
                sum[2] += green(pixel)
                sum[3] += blue(pixel)
            }
        }
        return seen.values.maxByOrNull { it[0] }?.let { rgb(it[1] / it[0], it[2] / it[0], it[3] / it[0]) }
    }

    private fun mean(pixels: IntArray): Int =
        rgb((pixels.sumOf { red(it).toLong() } / pixels.size).toInt(), (pixels.sumOf { green(it).toLong() } / pixels.size).toInt(), (pixels.sumOf { blue(it).toLong() } / pixels.size).toInt())

    /** The most common strong colour of the logo itself. */
    private fun mainColour(icon: IntArray, alphas: FloatArray): Int? {
        val seen = HashMap<Int, IntArray>()
        var all = 0
        icon.forEachIndexed { index, pixel ->
            if (alphas[index] < 0.5f) return@forEachIndexed
            all++
            if (!isColourful(pixel)) return@forEachIndexed
            val sum = seen.getOrPut((red(pixel) shr 6 shl 4) or (green(pixel) shr 6 shl 2) or (blue(pixel) shr 6)) { IntArray(4) }
            sum[0]++
            sum[1] += red(pixel)
            sum[2] += green(pixel)
            sum[3] += blue(pixel)
        }
        return seen.values.maxByOrNull { it[0] }?.takeIf { it[0] > all * 0.08f }?.let { rgb(it[1] / it[0], it[2] / it[0], it[3] / it[0]) }
    }

    private fun distance(a: Int, b: Int): Float {
        val r = (red(a) - red(b)).toFloat()
        val g = (green(a) - green(b)).toFloat()
        val blue = (blue(a) - blue(b)).toFloat()
        return sqrt(r * r + g * g + blue * blue)
    }

    private const val WHITE = -1
    private fun alpha(colour: Int) = colour ushr 24
    private fun red(colour: Int) = colour shr 16 and 0xFF
    private fun green(colour: Int) = colour shr 8 and 0xFF
    private fun blue(colour: Int) = colour and 0xFF
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
