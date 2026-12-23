package app.oglauncher.core.domain.tiles

object TileOrder {
    /** Moves [key] to the place held by [target], shifting the tiles between them. */
    fun <T> move(order: List<T>, key: T, target: T): List<T> {
        val from = order.indexOf(key)
        val to = order.indexOf(target)
        if (from < 0 || to < 0 || from == to) return order
        return order.toMutableList().apply { add(to, removeAt(from)) }
    }
}
