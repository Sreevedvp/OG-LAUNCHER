package app.oglauncher.core.domain.tiles

import app.oglauncher.core.domain.tiles.TileSize.MEDIUM
import app.oglauncher.core.domain.tiles.TileSize.SMALL
import app.oglauncher.core.domain.tiles.TileSize.WIDE
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePackerTest {
    @Test
    fun `three medium tiles fill a six column row`() {
        assertEquals(
            listOf(TilePosition(0, 0), TilePosition(2, 0), TilePosition(4, 0)),
            TilePacker.pack(listOf(MEDIUM, MEDIUM, MEDIUM), 6),
        )
    }

    @Test
    fun `small tiles fill the space beside a medium tile`() {
        assertEquals(
            listOf(TilePosition(0, 0), TilePosition(2, 0), TilePosition(3, 0), TilePosition(2, 1)),
            TilePacker.pack(listOf(MEDIUM, SMALL, SMALL, SMALL), 4),
        )
    }

    @Test
    fun `random layouts never overlap or leave the grid`() {
        val random = Random(8)
        repeat(10_000) {
            val columns = if (random.nextBoolean()) 4 else 6
            val sizes = List(random.nextInt(1, 40)) { TileSize.entries.random(random) }
            val positions = TilePacker.pack(sizes, columns)
            val seen = HashSet<Pair<Int, Int>>()
            sizes.zip(positions).forEach { (size, position) ->
                assertTrue(position.column >= 0 && position.column + size.columnsIn(columns) <= columns)
                for (row in 0 until size.rowsIn(columns)) for (column in 0 until size.columnsIn(columns)) {
                    assertTrue(seen.add(position.column + column to position.row + row))
                }
            }
        }
    }

    @Test
    fun `resizing visits every size and returns`() {
        assertEquals(TileSize.entries.toSet(), generateSequence(MEDIUM) { it.next(allowHero = true) }.take(4).toSet())
        assertEquals(MEDIUM, MEDIUM.next().next().next())
        assertEquals(2, TilePacker.rowCount(listOf(WIDE), TilePacker.pack(listOf(WIDE), 4), 4))
    }
}
