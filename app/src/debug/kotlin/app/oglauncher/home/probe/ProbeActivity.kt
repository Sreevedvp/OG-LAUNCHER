package app.oglauncher.home.probe

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Starts [ProbeService] from the foreground, as a real user action would. */
class ProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(
            Intent(this, ProbeService::class.java)
                .putExtra(ProbeService.EXTRA_BLOCK, intent.getStringExtra(ProbeService.EXTRA_BLOCK)),
        )
        finish()
    }
}
