package app.oglauncher.home

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class OgApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        UsageWorker.schedule(this)
    }
}
