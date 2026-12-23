package app.oglauncher.home.hub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.util.Date

enum class Link { WIFI, MOBILE, OTHER, NONE }

@Immutable
data class PhoneStatus(val time: String = "", val date: String = "", val battery: Int = -1, val charging: Boolean = false, val link: Link = Link.NONE)

/** What a status bar tells. Watches only while the hub is open. */
@Composable
fun rememberPhoneStatus(watching: Boolean): PhoneStatus {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var status by remember { mutableStateOf(PhoneStatus()) }
    DisposableEffect(watching, locale) {
        if (!watching) return@DisposableEffect onDispose { }

        fun tick() {
            val now = Date()
            status = status.copy(
                time = DateFormat.getTimeFormat(context).format(now),
                date = DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), now).toString(),
            )
        }

        fun power(intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: return
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            status = status.copy(battery = level * 100 / scale, charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = if (intent.action == Intent.ACTION_BATTERY_CHANGED) power(intent) else tick()
        }
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        power(ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED))
        tick()

        val network = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(changed: Network, can: NetworkCapabilities) {
                status = status.copy(
                    link = when {
                        can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Link.WIFI
                        can.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Link.MOBILE
                        else -> Link.OTHER
                    },
                )
            }

            override fun onLost(lost: Network) {
                status = status.copy(link = Link.NONE)
            }
        }
        network.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
        onDispose {
            context.unregisterReceiver(receiver)
            network.unregisterNetworkCallback(callback)
        }
    }
    return status
}

/** The camera light. Null when this phone has none. */
class Torch(context: Context) {
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val id = runCatching {
        cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull()
    val exists get() = id != null

    fun set(on: Boolean) {
        // Another app may be using the camera right now.
        runCatching { id?.let { cameras.setTorchMode(it, on) } }
    }

    fun watch(onChange: (Boolean) -> Unit): () -> Unit {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == id) onChange(enabled)
            }
        }
        cameras.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        return { cameras.unregisterTorchCallback(callback) }
    }
}
