package app.oglauncher.core.domain.tiles

/** Size in small-tile cells. */
enum class TileSize(val columns: Int, val rows: Int) {
    SMALL(1, 1),
    MEDIUM(2, 2),
    WIDE(4, 2);

    /** The order the resize button steps through. */
    fun next(): TileSize = when (this) {
        MEDIUM -> SMALL
        SMALL -> WIDE
        WIDE -> MEDIUM
    }
}

data class TilePosition(val column: Int, val row: Int)

object TilePacker {
    /**
     * Places tiles in order, each in the first free space reading left to right, top to bottom.
     * Tiles never overlap and never leave the grid.
     */
    fun pack(sizes: List<TileSize>, columns: Int): List<TilePosition> {
        require(columns >= TileSize.WIDE.columns) { "a wide tile needs ${TileSize.WIDE.columns} columns" }
        val taken = ArrayList<BooleanArray>()
        fun isTaken(column: Int, row: Int) = taken.getOrNull(row)?.get(column) == true

        var firstOpenRow = 0
        return sizes.map { size ->
            var row = firstOpenRow
            var column: Int
            while (true) {
                column = (0..columns - size.columns).firstOrNull { start ->
                    (row until row + size.rows).all { r ->
                        (start until start + size.columns).none { c -> isTaken(c, r) }
                    }
                } ?: -1
                if (column >= 0) break
                row++
            }
            while (taken.size < row + size.rows) taken += BooleanArray(columns)
            for (r in row until row + size.rows) {
                for (c in column until column + size.columns) taken[r][c] = true
            }
            while (firstOpenRow < taken.size && taken[firstOpenRow].all { it }) firstOpenRow++
            TilePosition(column, row)
        }
    }

    fun rowCount(sizes: List<TileSize>, positions: List<TilePosition>): Int =
        sizes.zip(positions).maxOfOrNull { (size, position) -> position.row + size.rows } ?: 0
}
