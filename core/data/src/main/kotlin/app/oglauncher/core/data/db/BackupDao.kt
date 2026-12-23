package app.oglauncher.core.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction

/** Everything worth moving to another phone. */
data class Everything(
    val apps: List<AppRow> = emptyList(),
    val tiles: List<TileRow> = emptyList(),
    val folders: List<FolderRow> = emptyList(),
    val sessions: List<UsageSessionRow> = emptyList(),
    val unlocks: List<UnlockRow> = emptyList(),
    val state: IngestState? = null,
    val locks: List<LockRow> = emptyList(),
    val allowed: List<LockAllowedRow> = emptyList(),
    val limits: List<LimitRow> = emptyList(),
)

@Dao
interface BackupDao {
    @Query("SELECT * FROM app") suspend fun apps(): List<AppRow>
    @Query("SELECT * FROM tile") suspend fun tiles(): List<TileRow>
    @Query("SELECT * FROM folder") suspend fun folders(): List<FolderRow>
    @Query("SELECT * FROM usage_session ORDER BY startAt") suspend fun sessions(): List<UsageSessionRow>
    @Query("SELECT * FROM `unlock` ORDER BY at") suspend fun unlocks(): List<UnlockRow>
    @Query("SELECT * FROM ingest_state WHERE source = 'usage'") suspend fun state(): IngestState?
    @Query("SELECT * FROM lock_session WHERE endedAt IS NOT NULL ORDER BY id") suspend fun locks(): List<LockRow>
    @Query("SELECT * FROM lock_allowed") suspend fun allowed(): List<LockAllowedRow>
    @Query("SELECT * FROM limit_rule") suspend fun limits(): List<LimitRow>

    /** One consistent picture, even while usage is being saved. */
    @Transaction
    suspend fun read() = Everything(apps(), tiles(), folders(), sessions(), unlocks(), state(), locks(), allowed(), limits())

    @Query("DELETE FROM tile") suspend fun clearTiles()
    @Query("DELETE FROM folder") suspend fun clearFolders()
    @Query("DELETE FROM usage_session") suspend fun clearSessions()
    @Query("DELETE FROM `unlock`") suspend fun clearUnlocks()
    @Query("DELETE FROM lock_session WHERE endedAt IS NOT NULL") suspend fun clearLocks()
    @Query("DELETE FROM lock_allowed") suspend fun clearAllowed()
    @Query("DELETE FROM limit_rule") suspend fun clearLimits()
    @Query("DELETE FROM limit_event") suspend fun clearLimitEvents()

    // Apps on this phone keep their own rows; only unknown ones are added.
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addApps(rows: List<AppRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addTiles(rows: List<TileRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFolders(rows: List<FolderRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addSessions(rows: List<UsageSessionRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addUnlocks(rows: List<UnlockRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addState(row: IngestState)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addLocks(rows: List<LockRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addAllowed(rows: List<LockAllowedRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addLimits(rows: List<LimitRow>)

    /** All or nothing. */
    @Transaction
    suspend fun replace(all: Everything, now: Long) {
        clearTiles(); clearFolders(); clearSessions(); clearUnlocks(); clearLocks(); clearAllowed(); clearLimits(); clearLimitEvents()
        addApps(all.apps.map { it.copy(removedAt = it.removedAt ?: now) })
        addTiles(all.tiles)
        addFolders(all.folders)
        addSessions(all.sessions)
        addUnlocks(all.unlocks)
        all.state?.let { addState(it) }
        addLocks(all.locks)
        addAllowed(all.allowed)
        addLimits(all.limits)
    }
}
