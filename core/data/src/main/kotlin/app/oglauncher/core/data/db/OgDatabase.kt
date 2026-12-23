package app.oglauncher.core.data.db

import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(
    entities = [
        AppRow::class, TileRow::class, UsageSessionRow::class, UnlockRow::class, IngestState::class,
        LockRow::class, LockAllowedRow::class, LimitRow::class, LimitEventRow::class,
    ],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class OgDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun tileDao(): TileDao
    abstract fun usageDao(): UsageDao
    abstract fun lockDao(): LockDao
    abstract fun limitDao(): LimitDao
}
