package app.oglauncher.home.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import app.oglauncher.core.design.R as DesignR

enum class CardShape(val width: Int, val height: Int) { STORY(1080, 1920), SQUARE(1080, 1080) }

/** Only finished text and numbers, so nothing private can slip in unseen. */
data class CardContent(
    val title: String,
    val number: String,
    val caption: String,
    val bars: List<Long>,
    val barNames: List<String>,
    val facts: List<Pair<String, String>>,
    /** Name, time, and share of the longest. */
    val lines: List<Triple<String, String, Float>>,
    val footer: String,
)

/** Draws the picture people share. Made in full size, so what is previewed is exactly what is sent. */
class ShareCard(context: Context) {
    private fun font(context: Context, id: Int): Typeface = ResourcesCompat.getFont(context, id) ?: Typeface.DEFAULT
    private val light = font(context, DesignR.font.selawik_light)
    private val regular = font(context, DesignR.font.selawik_regular)
    private val bold = font(context, DesignR.font.selawik_semibold)

    fun draw(content: CardContent, shape: CardShape, accent: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(shape.width, shape.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val story = shape == CardShape.STORY
        canvas.drawColor(accent)
        // White on pale colours cannot be read.
        val ink = if (luminance(accent) > 0.6) Color.BLACK else Color.WHITE
        val soft = Color.argb(190, Color.red(ink), Color.green(ink), Color.blue(ink))
        val faint = Color.argb(60, Color.red(ink), Color.green(ink), Color.blue(ink))
        val left = 90f
        val right = shape.width - 90f

        var y = if (story) 250f else 130f
        canvas.text(content.title, left, y, 52f, bold, soft, right - left)
        y += if (story) 250f else 190f
        canvas.text(content.number, left - 8f, y, if (story) 250f else 200f, light, ink, right - left)
        y += if (story) 80f else 62f
        canvas.text(content.caption, left, y, 44f, regular, soft, right - left)

        val chart = if (!story) 190f else if (content.lines.isEmpty()) 640f else 330f
        y += (if (story) 90f else 50f) + chart
        bars(canvas, content, left, right, y, chart, ink, faint)
        if (content.barNames.isNotEmpty()) {
            val step = (right - left) / content.barNames.size
            content.barNames.forEachIndexed { index, name ->
                val paint = paint(30f, regular, soft).apply { textAlign = Paint.Align.CENTER }
                canvas.drawText(name, left + step * (index + 0.5f), y + 46f, paint)
            }
            y += 46f
        }

        y += if (story) 130f else 90f
        val width = (right - left) / content.facts.size.coerceAtLeast(1)
        content.facts.forEachIndexed { index, (value, label) ->
            canvas.text(value, left + width * index, y, 62f, light, ink, width - 20f)
            canvas.text(label, left + width * index, y + 46f, 31f, regular, soft, width - 20f)
        }
        y += 46f

        // A square has no room for the list.
        if (story) {
            y += 110f
            content.lines.take(5).forEach { (name, time, share) ->
                val timePaint = paint(42f, bold, ink).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText(time, right, y, timePaint)
                canvas.text(name, left, y, 42f, regular, ink, right - left - timePaint.measureText(time) - 40f)
                canvas.drawRoundRect(RectF(left, y + 20f, left + (right - left) * share.coerceIn(0.01f, 1f), y + 29f), 5f, 5f, paint(0f, regular, soft))
                y += 98f
            }
        }
        canvas.text(content.footer, left, shape.height - (if (story) 130f else 56f), 36f, bold, soft, right - left)
        return bitmap
    }

    private fun bars(canvas: Canvas, content: CardContent, left: Float, right: Float, bottom: Float, height: Float, ink: Int, faint: Int) {
        val most = content.bars.maxOrNull()?.coerceAtLeast(1) ?: return
        val step = (right - left) / content.bars.size
        val gap = step * (if (content.bars.size > 10) 0.25f else 0.18f)
        content.bars.forEachIndexed { index, value ->
            val x = left + step * index + gap / 2
            val tall = (height * value / most).coerceAtLeast(6f)
            canvas.drawRoundRect(RectF(x, bottom - tall, x + step - gap, bottom), 8f, 8f, paint(0f, regular, if (value > 0) ink else faint))
        }
    }

    /** Shrinks a little, then cuts off, so long names and big numbers never leave the card. */
    private fun Canvas.text(text: String, x: Float, y: Float, size: Float, face: Typeface, color: Int, room: Float) {
        val paint = paint(size, face, color)
        val wide = paint.measureText(text)
        if (wide > room) paint.textSize = size * (room / wide).coerceAtLeast(0.6f)
        drawText(TextUtils.ellipsize(text, paint, room, TextUtils.TruncateAt.END).toString(), x, y, paint)
    }

    private fun paint(size: Float, face: Typeface, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = face
        this.color = color
    }

    private fun luminance(color: Int) = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255
}
