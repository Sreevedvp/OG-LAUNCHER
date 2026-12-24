package app.oglauncher.home

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.view.View
import app.oglauncher.core.data.db.AppRow

/** Everything that hands control to another app. Each returns false if Android refused. */
class AppActions(private val context: Context, private val view: View) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)

    fun open(app: AppRow): Boolean = attempt {
        // Our tiles have already left, so the app should simply appear. Android ignores custom animations
        // between apps, but a "scale up" that starts at full size gives a quiet fade instead of a slide.
        val options = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height).toBundle()
        launcherApps.startMainActivity(app.component(), Process.myUserHandle(), null, options)
    }

    fun start(intent: Intent): Boolean = attempt {
        context.startActivity(intent, ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height).toBundle())
    }

    fun showInfo(app: AppRow): Boolean = attempt {
        launcherApps.startAppDetailsActivity(app.component(), Process.myUserHandle(), null, null)
    }

    fun uninstall(app: AppRow): Boolean = attempt {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)))
    }

    private fun AppRow.component() = ComponentName(packageName, activityName)

    private inline fun attempt(action: () -> Unit): Boolean = try {
        action()
        true
    } catch (_: RuntimeException) {
        // The app was removed, disabled or is not ours to start.
        false
    }
}
