package app.oglauncher.home

import android.app.Application
import app.oglauncher.home.focus.FocusNotices
import app.oglauncher.home.safety.CrashLog
import app.oglauncher.home.safety.SafeMode
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class OgApplication : Application() {
    override fun onCreate() {
        // First, because it may have to move a damaged database out of the way.
        SafeMode.install(this)
        super.onCreate()
        UsageWorker.schedule(this)
        if (CrashLog.hasNews(this)) FocusNotices.crashed(this)
    }
}
