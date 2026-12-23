package app.oglauncher.core.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import app.oglauncher.core.domain.lock.Clocks
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class PhoneClock @Inject constructor(@ApplicationContext private val context: Context) {
    fun now() = Clocks(
        wall = System.currentTimeMillis(),
        elapsed = SystemClock.elapsedRealtime(),
        boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
    )
}
