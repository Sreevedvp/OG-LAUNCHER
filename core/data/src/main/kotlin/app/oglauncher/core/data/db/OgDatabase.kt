package app.oglauncher.core.data.db

import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(
    entities = [AppRow::class, TileRow::class, UsageSessionRow::class, UnlockRow::class, IngestState::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class OgDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun tileDao(): TileDao
    abstract fun usageDao(): UsageDao
}
