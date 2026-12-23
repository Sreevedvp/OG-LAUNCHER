package app.oglauncher.core.data.db

import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(entities = [AppRow::class, TileRow::class], version = 1)
abstract class OgDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun tileDao(): TileDao
}
