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

    /** Includes removed apps, so their history still counts. */
    @Query("SELECT DISTINCT packageName FROM app")
    fun observeKnownPackages(): Flow<List<String>>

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
        """SELECT tile.* FROM tile LEFT JOIN app ON app.`key` = tile.appKey
           WHERE (app.`key` IS NOT NULL AND app.removedAt IS NULL) OR tile.appKey LIKE 'folder:%' OR tile.appKey LIKE 'widget:%'
           ORDER BY tile.position""",
    )
    fun observe(): Flow<List<TileRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(tiles: List<TileRow>)

    @Query("INSERT OR IGNORE INTO tile (appKey, size, position) SELECT :appKey, :size, COALESCE(MAX(position), 0) + 1 FROM tile")
    suspend fun pin(appKey: String, size: TileSize)

    @Query("UPDATE tile SET position = position + 1")
    suspend fun shiftAll()

    @Upsert
    suspend fun put(tile: TileRow)

    @Transaction
    suspend fun placeFirst(tile: TileRow) {
        shiftAll()
        put(tile)
    }

    @Query("DELETE FROM tile WHERE appKey = :appKey")
    suspend fun unpin(appKey: String)

    @Query("UPDATE tile SET size = :size WHERE appKey = :appKey")
    suspend fun resize(appKey: String, size: TileSize)

    @Query("UPDATE tile SET position = :position WHERE appKey = :appKey")
    suspend fun move(appKey: String, position: Int)

    @Transaction
    suspend fun reorder(keys: List<String>) = keys.forEachIndexed { index, key -> move(key, index) }

    @Query("SELECT * FROM folder")
    fun observeFolders(): Flow<List<FolderRow>>

    @Upsert
    suspend fun saveFolder(folder: FolderRow)

    @Query("UPDATE tile SET folder = :folder WHERE appKey = :appKey")
    suspend fun setFolder(appKey: String, folder: String?)

    @Query("SELECT COALESCE(MAX(position), 0) + 1 FROM tile")
    suspend fun nextPosition(): Int

    @Query("UPDATE tile SET folder = NULL WHERE folder = :key")
    suspend fun emptyFolder(key: String)

    @Query("DELETE FROM folder WHERE `key` = :key")
    suspend fun deleteFolderRow(key: String)

    /** The new folder takes the place of the tile it starts with. */
    @Transaction
    suspend fun createFolder(folder: FolderRow, first: String) {
        val place = position(first) ?: nextPosition()
        saveFolder(folder)
        put(TileRow(folder.key, TileSize.MEDIUM, place))
        setFolder(first, folder.key)
    }

    @Query("SELECT position FROM tile WHERE appKey = :appKey")
    suspend fun position(appKey: String): Int?

    @Query("SELECT COUNT(*) FROM tile WHERE folder = :key")
    suspend fun countIn(key: String): Int

    @Transaction
    suspend fun putInFolder(appKey: String, folder: String) {
        add(listOf(TileRow(appKey, TileSize.MEDIUM, nextPosition())))
        setFolder(appKey, folder)
    }

    /** Back onto Start, at the end. The last one out removes the folder. */
    @Transaction
    suspend fun takeOut(appKey: String, folder: String) {
        move(appKey, nextPosition())
        setFolder(appKey, null)
        if (countIn(folder) == 0) removeFolder(folder)
    }

    /** What was inside goes back onto Start. */
    @Transaction
    suspend fun removeFolder(key: String) {
        emptyFolder(key)
        unpin(key)
        deleteFolderRow(key)
    }
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM ingest_state WHERE source = 'usage'")
    suspend fun state(): IngestState?

    @Query("SELECT * FROM ingest_state WHERE source = 'usage'")
    fun observeState(): Flow<IngestState?>

    @Query("SELECT * FROM usage_session WHERE endAt > :from AND startAt < :to ORDER BY startAt")
    fun sessions(from: Long, to: Long): Flow<List<UsageSessionRow>>

    @Query("SELECT at FROM `unlock` WHERE at >= :from AND at < :to")
    fun unlocks(from: Long, to: Long): Flow<List<Long>>

    @Query("DELETE FROM usage_session WHERE startAt >= :from")
    suspend fun forgetFrom(from: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSessions(sessions: List<UsageSessionRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addUnlocks(unlocks: List<UnlockRow>)

    @Upsert
    suspend fun saveState(state: IngestState)

    @Query("DELETE FROM usage_session WHERE endAt < :before")
    suspend fun forgetSessions(before: Long)

    @Query("DELETE FROM `unlock` WHERE at < :before")
    suspend fun forgetUnlocks(before: Long)

    @Query("DELETE FROM app WHERE removedAt IS NOT NULL")
    suspend fun forgetRemovedApps()

    @Query("DELETE FROM lock_session WHERE endedAt < :before")
    suspend fun forgetLocks(before: Long)

    @Query("DELETE FROM limit_event WHERE date < :before")
    suspend fun forgetLimitEvents(before: String)

    @Transaction
    suspend fun prune(before: Long, date: String) {
        forgetSessions(before)
        forgetUnlocks(before)
        forgetLocks(before)
        forgetLimitEvents(date)
    }

    /** Everything recorded so far. A running lock, the limits and today's warnings stay. */
    @Transaction
    suspend fun forgetAll(date: String, state: IngestState) {
        prune(Long.MAX_VALUE, date)
        forgetRemovedApps()
        saveState(state)
    }

    /** All or nothing, so running an import twice or crashing halfway cannot double count. */
    @Transaction
    suspend fun replaceFrom(from: Long, sessions: List<UsageSessionRow>, unlocks: List<UnlockRow>, state: IngestState) {
        forgetFrom(from)
        addSessions(sessions)
        addUnlocks(unlocks)
        saveState(state)
    }
}
