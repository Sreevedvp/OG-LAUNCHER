package app.oglauncher.core.domain.tiles

/** Size in small-tile cells. */
enum class TileSize(private val columns: Int, private val rows: Int) {
    SMALL(1, 1),
    MEDIUM(2, 2),
    WIDE(4, 2),

    /** Fills the whole width. Only for tiles with something worth that much room. */
    HERO(0, 4);

    fun columnsIn(grid: Int): Int = if (this == HERO) grid else columns

    /** Cells are bigger in the four column grid, so a hero needs fewer rows there. */
    fun rowsIn(grid: Int): Int = if (this == HERO && grid <= 4) 3 else rows

    /** Widgets need room to be useful, so they skip the smallest size. */
    fun nextForWidget(): TileSize = when (this) {
        SMALL, HERO -> MEDIUM
        MEDIUM -> WIDE
        WIDE -> HERO
    }

    /** The order the resize button steps through. */
    fun next(allowHero: Boolean = false): TileSize = when (this) {
        MEDIUM -> SMALL
        SMALL -> WIDE
        WIDE -> if (allowHero) HERO else MEDIUM
        HERO -> MEDIUM
    }
}

data class TilePosition(val column: Int, val row: Int)

object TilePacker {
    /**
     * Places tiles in order, each in the first free space reading left to right, top to bottom.
     * Tiles never overlap and never leave the grid.
     */
    fun pack(sizes: List<TileSize>, columns: Int): List<TilePosition> {
        require(columns >= 4) { "a wide tile needs ${4} columns" }
        val taken = ArrayList<BooleanArray>()
        fun isTaken(column: Int, row: Int) = taken.getOrNull(row)?.get(column) == true

        var firstOpenRow = 0
        return sizes.map { size ->
            var row = firstOpenRow
            var column: Int
            while (true) {
                column = (0..columns - size.columnsIn(columns)).firstOrNull { start ->
                    (row until row + size.rowsIn(columns)).all { r ->
                        (start until start + size.columnsIn(columns)).none { c -> isTaken(c, r) }
                    }
                } ?: -1
                if (column >= 0) break
                row++
            }
            while (taken.size < row + size.rowsIn(columns)) taken += BooleanArray(columns)
            for (r in row until row + size.rowsIn(columns)) {
                for (c in column until column + size.columnsIn(columns)) taken[r][c] = true
            }
            while (firstOpenRow < taken.size && taken[firstOpenRow].all { it }) firstOpenRow++
            TilePosition(column, row)
        }
    }

    fun rowCount(sizes: List<TileSize>, positions: List<TilePosition>, columns: Int): Int =
        sizes.zip(positions).maxOfOrNull { (size, position) -> position.row + size.rowsIn(columns) } ?: 0
}
