package app.oglauncher.core.domain.tiles

import org.junit.Assert.assertEquals
import org.junit.Test

class TileOrderTest {
    @Test
    fun `moves forwards, backwards and ignores strangers`() {
        val order = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), TileOrder.move(order, "a", "c"))
        assertEquals(listOf("d", "a", "b", "c"), TileOrder.move(order, "d", "a"))
        assertEquals(order, TileOrder.move(order, "a", "z"))
    }
}
