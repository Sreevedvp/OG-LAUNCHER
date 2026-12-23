package app.oglauncher.home

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.oglauncher.core.data.UsageRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Saves usage several times a day, so nothing is lost even if Start is rarely opened. */
class UsageWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun usage(): UsageRepository
    }

    override suspend fun doWork(): Result {
        // Without permission there is nothing to retry; the next run checks again.
        EntryPointAccessors.fromApplication<Dependencies>(applicationContext).usage().refresh()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "usage", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<UsageWorker>(3, TimeUnit.HOURS).build(),
            )
        }
    }
}
