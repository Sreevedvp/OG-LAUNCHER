package app.oglauncher.core.domain.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExponentialEaseTest {
    private val ease = ExponentialEase()

    @Test
    fun `starts at zero and ends at one`() {
        listOf(ease::easeIn, ease::easeOut).forEach { curve ->
            assertEquals(0f, curve(0f), 1e-6f)
            assertEquals(1f, curve(1f), 1e-6f)
        }
    }

    @Test
    fun `never moves backwards`() {
        listOf(ease::easeIn, ease::easeOut).forEach { curve ->
            val values = (0..100).map { curve(it / 100f) }
            assertTrue(values.zipWithNext().all { (a, b) -> b >= a })
        }
    }

    @Test
    fun `ease out does most of its movement early`() {
        assertTrue(ease.easeOut(0.25f) > 0.7f)
        assertTrue(ease.easeIn(0.25f) < 0.1f)
    }

    @Test
    fun `clamps values outside the range`() {
        assertEquals(0f, ease.easeOut(-1f), 1e-6f)
        assertEquals(1f, ease.easeIn(2f), 1e-6f)
    }
}
