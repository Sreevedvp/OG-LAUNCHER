package app.oglauncher.core.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class SystemRole { PHONE, MESSAGES, BROWSER, PEOPLE, CALENDAR, PHOTOS, CAMERA, MAIL, SETTINGS, CLOCK, CALCULATOR, FILES, STORE, MAPS, MUSIC }

/** Finds which installed app does each everyday job on this phone. */
class SystemApps @Inject constructor(@ApplicationContext private val context: Context) {

    val ownPackage: String get() = context.packageName

    fun packageFor(role: SystemRole): String? = when (role) {
        SystemRole.PHONE -> context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        SystemRole.MESSAGES -> Telephony.Sms.getDefaultSmsPackage(context)
        SystemRole.BROWSER -> resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
        SystemRole.PEOPLE -> category(Intent.CATEGORY_APP_CONTACTS)
        SystemRole.CALENDAR -> category(Intent.CATEGORY_APP_CALENDAR)
        SystemRole.PHOTOS -> category(Intent.CATEGORY_APP_GALLERY)
        SystemRole.CAMERA -> resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        SystemRole.MAIL -> category(Intent.CATEGORY_APP_EMAIL)
        SystemRole.SETTINGS -> resolve(Intent(Settings.ACTION_SETTINGS))
        SystemRole.CLOCK -> resolve(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        SystemRole.CALCULATOR -> category(Intent.CATEGORY_APP_CALCULATOR)
        SystemRole.FILES -> category(Intent.CATEGORY_APP_FILES)
        SystemRole.STORE -> category(Intent.CATEGORY_APP_MARKET)
        SystemRole.MAPS -> category(Intent.CATEGORY_APP_MAPS)
        // With several music apps and no default, Android names none.
        SystemRole.MUSIC -> category(Intent.CATEGORY_APP_MUSIC) ?: knownMusic.firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
    }

    private val knownMusic = listOf(
        "com.google.android.apps.youtube.music", "com.spotify.music", "com.apple.android.music", "com.amazon.mp3", "com.jio.media.jiobeats", "com.gaana",
    )

    /** Apps no lock or limit may ever take away: calls, settings, alarms and ourselves. */
    fun alwaysAllowed(): Set<String> = setOfNotNull(
        packageFor(SystemRole.PHONE),
        context.getSystemService(TelecomManager::class.java)?.systemDialerPackage,
        packageFor(SystemRole.SETTINGS),
        packageFor(SystemRole.CLOCK),
        ownPackage,
    )

    /** False on a phone whose phone app we cannot find. Locking it could cut someone off. */
    fun callsAreSafe(): Boolean =
        packageFor(SystemRole.PHONE) != null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    fun roles(): Map<String, SystemRole> =
        SystemRole.entries.reversed().mapNotNull { role -> packageFor(role)?.let { it to role } }.toMap()

    private fun category(name: String) = resolve(Intent(Intent.ACTION_MAIN).addCategory(name), flags = 0)

    private fun resolve(intent: Intent, flags: Int = PackageManager.MATCH_DEFAULT_ONLY): String? =
        context.packageManager.resolveActivity(intent, flags)
            ?.activityInfo?.packageName
            // With no default chosen, Android answers with its own chooser.
            ?.takeUnless { it == "android" }
}
