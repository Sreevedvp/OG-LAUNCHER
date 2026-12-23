package app.oglauncher.core.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.UserHandle
import android.util.Log
import app.oglauncher.core.data.db.AppDao
import app.oglauncher.core.data.db.AppRow
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** Keeps the app table in step with what is installed. */
@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val dao: AppDao,
    private val tiles: TileRepository,
    @AppScope private val scope: CoroutineScope,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private var started = false

    val installed: Flow<List<AppRow>> = dao.observeInstalled()

    /** Safe to call more than once. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            packageChanges().conflate().collect {
                val now = System.currentTimeMillis()
                val apps = readInstalled()
                // An empty answer means the system is not ready, not that every app is gone.
                if (apps.isNotEmpty()) {
                    dao.sync(apps, now)
                    tiles.fillStartOnce(apps)
                    tiles.placeHeroOnce(apps)
                }
            }
        }
    }

    private fun readInstalled(): List<AppRow> = try {
        launcherApps.getActivityList(null, Process.myUserHandle()).map {
            AppRow(
                key = it.componentName.flattenToString(),
                packageName = it.componentName.packageName,
                activityName = it.componentName.className,
                label = it.label.toString(),
                isSystem = it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                installedAt = it.firstInstallTime,
            )
        }
    } catch (e: RuntimeException) {
        Log.w("AppRepository", "Could not read installed apps", e)
        emptyList()
    }

    private fun packageChanges(): Flow<Unit> = callbackFlow {
        val thread = HandlerThread("package-changes").apply { start() }
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) = changed()
            override fun onPackageRemoved(packageName: String, user: UserHandle) = changed()
            override fun onPackageChanged(packageName: String, user: UserHandle) = changed()
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = changed()
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = changed()

            private fun changed() {
                trySend(Unit)
            }
        }
        launcherApps.registerCallback(callback, Handler(thread.looper))
        send(Unit)
        awaitClose {
            launcherApps.unregisterCallback(callback)
            thread.quitSafely()
        }
    }
}
