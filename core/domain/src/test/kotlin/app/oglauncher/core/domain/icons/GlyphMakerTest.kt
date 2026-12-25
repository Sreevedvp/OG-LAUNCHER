package app.oglauncher.core.domain.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphMakerTest {
    private val size = 40
    private val red = 0xFFE02020.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val clear = 0

    private fun picture(colour: (x: Int, y: Int) -> Int) = IntArray(size * size) { colour(it % size, it / size) }
    private fun square(x: Int, y: Int, from: Int, until: Int) = x in from until until && y in from until until
    private fun Glyph.at(x: Int, y: Int) = pixels[y * size + x] ushr 24

    @Test
    fun `a white logo on a red plate`() {
        val glyph = GlyphMaker.make(picture { x, y -> if (square(x, y, 14, 26)) white else red }, picture { _, _ -> red }, size)
        assertEquals(255, glyph.at(20, 20))
        assertEquals(0, glyph.at(5, 5))
        assertTrue(GlyphMaker.isColourful(checkNotNull(glyph.block)))
    }

    @Test
    fun `a red logo on white gives a red block, and its white middle stays open`() {
        val icon = picture { x, y -> if (square(x, y, 18, 22)) white else if (square(x, y, 12, 28)) red else white }
        val glyph = GlyphMaker.make(icon, picture { _, _ -> white }, size)
        assertEquals(255, glyph.at(14, 14))
        assertEquals(0, glyph.at(20, 20))
        assertEquals(0, glyph.at(3, 3))
        assertEquals(0xE0, checkNotNull(glyph.block) shr 16 and 0xFF)
    }

    @Test
    fun `an old icon with its own plate, seen without layers`() {
        val icon = picture { x, y -> if (!square(x, y, 3, 37)) clear else if (square(x, y, 15, 25)) white else red }
        val glyph = GlyphMaker.make(icon, null, size)
        assertEquals(255, glyph.at(20, 20))
        assertEquals(0, glyph.at(8, 8))
        assertEquals(0, glyph.at(0, 0))
    }

    @Test
    fun `a bare shape keeps its outline`() {
        val glyph = GlyphMaker.make(picture { x, y -> if (square(x, y, 10, 30)) red else clear }, null, size)
        assertEquals(255, glyph.at(20, 20))
        assertEquals(0, glyph.at(2, 2))
    }

    @Test
    fun `a logo on a coloured plate on a white plate`() {
        val icon = picture { x, y -> if (square(x, y, 16, 24)) white else if (square(x, y, 6, 34)) red else white }
        val glyph = GlyphMaker.make(icon, picture { _, _ -> white }, size)
        assertEquals(255, glyph.at(20, 20))
        assertEquals(0, glyph.at(11, 11))
        assertEquals(0, glyph.at(2, 2))
        assertEquals(0xE0, checkNotNull(glyph.block) shr 16 and 0xFF)
    }

    @Test
    fun `a gradient behind the logo is not part of it`() {
        fun plate(x: Int) = (0xFF shl 24) or ((40 + x * 4) shl 16) or (30 shl 8) or 160
        val glyph = GlyphMaker.make(picture { x, y -> if (square(x, y, 14, 26)) white else plate(x) }, picture { x, _ -> plate(x) }, size)
        assertEquals(255, glyph.at(20, 20))
        assertEquals(0, glyph.at(2, 20))
        assertEquals(0, glyph.at(38, 20))
    }

    @Test
    fun `a photo still gives something to see`() {
        val glyph = GlyphMaker.make(picture { x, y -> (0xFF shl 24) or ((x * 6) shl 16) or ((y * 6) shl 8) or ((x * y) % 256) }, null, size)
        assertTrue(glyph.pixels.map { it ushr 24 }.average() in 10.0..200.0)
    }

    @Test
    fun `black on white has no colour of its own`() =
        assertNull(GlyphMaker.make(picture { x, y -> if (square(x, y, 12, 28)) 0xFF000000.toInt() else white }, picture { _, _ -> white }, size).block)

    @Test
    fun `white can be read on every block`() {
        val yellow = GlyphMaker.deepen(0xFFFFE000.toInt())
        assertTrue((yellow shr 16 and 0xFF) * 0.299 + (yellow shr 8 and 0xFF) * 0.587 + (yellow and 0xFF) * 0.114 <= 140)
        assertEquals(red, GlyphMaker.deepen(red))
    }
}
