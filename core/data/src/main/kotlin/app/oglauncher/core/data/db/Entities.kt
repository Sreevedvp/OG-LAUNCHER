package app.oglauncher.core.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import app.oglauncher.core.domain.tiles.TileSize

/** One launchable app. Removed apps stay, so later usage history keeps their names. */
@Entity(tableName = "app")
data class AppRow(
    /** `package/activity`. */
    @PrimaryKey val key: String,
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystem: Boolean,
    val installedAt: Long,
    val removedAt: Long? = null,
)

@Entity(tableName = "tile")
data class TileRow(
    @PrimaryKey val appKey: String,
    val size: TileSize,
    val position: Int,
)
