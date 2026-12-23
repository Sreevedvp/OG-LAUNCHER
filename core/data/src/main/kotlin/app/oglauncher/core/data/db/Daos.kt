package app.oglauncher.core.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import app.oglauncher.core.domain.tiles.TileSize
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM app WHERE removedAt IS NULL")
    fun observeInstalled(): Flow<List<AppRow>>

    @Upsert
    suspend fun save(apps: List<AppRow>)

    @Query("UPDATE app SET removedAt = :now WHERE removedAt IS NULL AND `key` NOT IN (:present)")
    suspend fun markMissing(present: List<String>, now: Long)

    /** Makes the table match what is installed right now. */
    @Transaction
    suspend fun sync(installed: List<AppRow>, now: Long) {
        save(installed)
        markMissing(installed.map { it.key }, now)
    }
}

@Dao
interface TileDao {
    /** Tiles of removed apps are hidden, and return if the app does. */
    @Query(
        """SELECT tile.* FROM tile JOIN app ON app.`key` = tile.appKey
           WHERE app.removedAt IS NULL ORDER BY tile.position""",
    )
    fun observe(): Flow<List<TileRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(tiles: List<TileRow>)

    @Query("INSERT OR IGNORE INTO tile (appKey, size, position) SELECT :appKey, :size, COALESCE(MAX(position), 0) + 1 FROM tile")
    suspend fun pin(appKey: String, size: TileSize)

    @Query("DELETE FROM tile WHERE appKey = :appKey")
    suspend fun unpin(appKey: String)

    @Query("UPDATE tile SET size = :size WHERE appKey = :appKey")
    suspend fun resize(appKey: String, size: TileSize)
}
