package app.oglauncher.core.data.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/** Remembers how far each data source has been imported. */
@Entity(tableName = "ingest_state")
data class IngestState(
    @PrimaryKey val source: String,
    val lastEventAt: Long,
    val lastRunAt: Long,
    val lastError: String? = null,
)

@Dao
interface IngestStateDao {
    @Upsert
    suspend fun save(state: IngestState)

    @Query("SELECT * FROM ingest_state WHERE source = :source")
    fun observe(source: String): Flow<IngestState?>
}
