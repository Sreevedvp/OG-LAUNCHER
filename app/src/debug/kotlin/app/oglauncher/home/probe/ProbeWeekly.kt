package app.oglauncher.home.probe

import android.app.Activity
import android.os.Bundle
import app.oglauncher.home.stats.WeeklySender
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Sends the weekly review for the last seven days right now. */
class ProbeWeekly : Activity() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Needs {
        fun weekly(): WeeklySender
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runBlocking { EntryPointAccessors.fromApplication<Needs>(applicationContext).weekly().send(applicationContext, LocalDate.now()) }
        finish()
    }
}
