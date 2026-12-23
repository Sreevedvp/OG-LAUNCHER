package app.oglauncher.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.oglauncher.core.data.db.AppDao
import app.oglauncher.core.data.db.BackupDao
import app.oglauncher.core.data.db.LimitDao
import app.oglauncher.core.data.db.LockDao
import app.oglauncher.core.data.db.OgDatabase
import app.oglauncher.core.data.db.TileDao
import app.oglauncher.core.data.db.UsageDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Work that should outlive any one screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): OgDatabase =
        Room.databaseBuilder<OgDatabase>(context, DataCare.DATABASE)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    @Provides
    fun appDao(database: OgDatabase): AppDao = database.appDao()

    @Provides
    fun tileDao(database: OgDatabase): TileDao = database.tileDao()

    @Provides
    fun usageDao(database: OgDatabase): UsageDao = database.usageDao()

    @Provides
    fun lockDao(database: OgDatabase): LockDao = database.lockDao()

    @Provides
    fun limitDao(database: OgDatabase): LimitDao = database.limitDao()

    @Provides
    fun backupDao(database: OgDatabase): BackupDao = database.backupDao()

    @Provides
    @Singleton
    fun preferences(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            // Better default settings than a launcher that cannot start.
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            migrations = listOf(DataCare.refill(context)),
        ) { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
