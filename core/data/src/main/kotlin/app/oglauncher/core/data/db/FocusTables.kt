package app.oglauncher.core.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

data class SavedClocks(val wall: Long, val elapsed: Long, val boot: Int)

/** A lock, running while [endedAt] is null. */
@Entity(tableName = "lock_session")
data class LockRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val durationMs: Long,
    val remainingMs: Long,
    @Embedded(prefix = "saved_") val saved: SavedClocks,
    @Embedded(prefix = "exit_") val exitAsked: SavedClocks? = null,
    val attempts: Int = 0,
    val endedAt: Long? = null,
    val completed: Boolean = false,
)

/** Apps that stay usable during a lock, besides the ones that always do. */
@Entity(tableName = "lock_allowed")
data class LockAllowedRow(@PrimaryKey val packageName: String)

/** [packageName] is empty for a limit on the whole phone. */
@Entity(tableName = "limit_rule", indices = [Index("packageName", unique = true)])
data class LimitRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val minutes: Int,
    /** Bit 0 is Monday. */
    val days: Int,
    val block: Boolean,
)

/** Remembers what was already said or put off, so nothing is announced twice in a day. */
@Entity(tableName = "limit_event", primaryKeys = ["ruleId", "date", "kind"])
data class LimitEventRow(val ruleId: Long, val date: String, val kind: String, @ColumnInfo(defaultValue = "1") val count: Int = 1)

@Dao
interface LockDao {
    @Query("SELECT * FROM lock_session WHERE endedAt IS NULL ORDER BY id DESC LIMIT 1")
    fun observeRunning(): Flow<LockRow?>

    @Query("SELECT * FROM lock_session WHERE endedAt IS NULL ORDER BY id DESC LIMIT 1")
    suspend fun running(): LockRow?

    @Query("SELECT * FROM lock_session WHERE endedAt IS NOT NULL ORDER BY id DESC LIMIT 400")
    fun observePast(): Flow<List<LockRow>>

    @Upsert
    suspend fun save(lock: LockRow)

    @Query("UPDATE lock_session SET attempts = attempts + 1 WHERE id = :id")
    suspend fun countAttempt(id: Long)

    @Query("UPDATE lock_session SET endedAt = :now, completed = :completed, remainingMs = 0 WHERE id = :id AND endedAt IS NULL")
    suspend fun end(id: Long, now: Long, completed: Boolean)

    @Query("SELECT packageName FROM lock_allowed")
    fun observeAllowed(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun allow(app: LockAllowedRow)

    @Query("DELETE FROM lock_allowed WHERE packageName = :packageName")
    suspend fun disallow(packageName: String)
}

@Dao
interface LimitDao {
    @Query("SELECT * FROM limit_rule ORDER BY packageName")
    fun observe(): Flow<List<LimitRow>>

    @Upsert
    suspend fun save(rule: LimitRow)

    @Query("SELECT id FROM limit_rule WHERE packageName = :packageName")
    suspend fun idFor(packageName: String): Long?

    @Query("DELETE FROM limit_rule WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM limit_event WHERE date = :date")
    fun observeEvents(date: String): Flow<List<LimitEventRow>>

    @Query("SELECT count FROM limit_event WHERE ruleId = :ruleId AND date = :date AND kind = :kind")
    suspend fun count(ruleId: Long, date: String, kind: String): Int?

    @Upsert
    suspend fun put(event: LimitEventRow)

    /** Returns how often this has now happened today. */
    @Transaction
    suspend fun record(ruleId: Long, date: String, kind: String): Int {
        val next = (count(ruleId, date, kind) ?: 0) + 1
        put(LimitEventRow(ruleId, date, kind, next))
        return next
    }
}
