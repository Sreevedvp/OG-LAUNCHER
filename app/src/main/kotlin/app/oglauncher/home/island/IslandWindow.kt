package app.oglauncher.home.island

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.Box

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.design.Accent
import app.oglauncher.home.MainActivity
import app.oglauncher.home.focus.leftNow
import kotlinx.coroutines.delay

/** Where the island goes on this phone, read from its camera hole. */
data class IslandPlace(val camera: Dp, val height: Dp, val top: Dp, val shift: Dp) {
    companion object {
        /** Works for a hole in the middle, a notch, a camera in the corner, and no camera at all. */
        fun on(context: Context): IslandPlace {
            val density = context.resources.displayMetrics.density
            val screen = context.resources.displayMetrics.widthPixels
            val hole = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout?.boundingRectTop?.takeUnless { it.isEmpty }
            val usual = IslandPlace(camera = 0.dp, height = 32.dp, top = 6.dp, shift = 0.dp)
            if (hole == null) return usual
            val offCentre = hole.centerX() - screen / 2
            // A camera in the corner leaves the middle free. A very wide notch leaves no room beside it.
            if (kotlin.math.abs(offCentre) > screen * 0.12f) return usual
            if (hole.width() > screen * 0.4f) return usual.copy(top = (hole.height() / density).dp + 4.dp)
            val height = (hole.height() / density).dp.coerceIn(30.dp, 44.dp)
            return IslandPlace(
                camera = (hole.width() / density).dp + 6.dp,
                height = height,
                top = ((hole.centerY() / density).dp - height / 2).coerceAtLeast(2.dp),
                shift = (offCentre / density).dp,
            )
        }
    }
}

/** Shows the island above other apps. Needs the "display over other apps" permission. */
class IslandWindow(private val context: Context) : LifecycleOwner, SavedStateRegistryOwner {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry

    private var view: ComposeView? = null
    private var lock by mutableStateOf<RunningLock?>(null)
    private var accent by mutableStateOf(Accent.Default)
    private var open by mutableStateOf(false)

    init {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    /** Call on the main thread. Null takes the island away. */
    fun show(value: RunningLock?, color: Accent) {
        accent = color
        lock = value
        if (value == null || !Settings.canDrawOverlays(context)) remove() else if (view == null) add()
    }

    private fun add() {
        val place = IslandPlace.on(context)
        val content = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@IslandWindow)
            setViewTreeSavedStateRegistryOwner(this@IslandWindow)
            setContent {
                val current = lock ?: return@setContent
                // Inside other apps Android'"'"'s status bar lies on top and takes the touches, so it opens by itself.
                LaunchedEffect(current.id) {
                    delay(600)
                    for (moment in listOf(Long.MAX_VALUE, 5 * 60_000L, 60_000L)) {
                        val wait = current.leftNow() - moment
                        if (moment != Long.MAX_VALUE && wait < 0) continue
                        if (moment != Long.MAX_VALUE) delay(wait)
                        if (startIsInFront) continue
                        resize(place, big = true)
                        open = true
                    }
                }
                LaunchedEffect(open) {
                    if (open) {
                        delay(CLOSES_AFTER_MS)
                        open = false
                    } else {
                        // Let it shrink before its window does.
                        delay(500)
                    }
                    resize(place, open)
                }
                Box(contentAlignment = Alignment.TopCenter) {
                    Island(
                        current, accent.color, place.camera, place.height, open,
                        onToggle = {
                            if (!open) resize(place, big = true)
                            open = !open
                        },
                        onStart = {
                            open = false
                            context.startActivity(Intent(context, MainActivity::class.java).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                    )
                }
            }
        }
        try {
            windows.addView(content, layout(place, big = false))
            view = content
            registry.currentState = Lifecycle.State.RESUMED
        } catch (_: RuntimeException) {
            // The permission was withdrawn a moment ago. The notification still shows the time.
        }
    }

    private fun resize(place: IslandPlace, big: Boolean) {
        view?.let { runCatching { windows.updateViewLayout(it, layout(place, big)) } }
    }

    private fun layout(place: IslandPlace, big: Boolean): WindowManager.LayoutParams {
        val density = context.resources.displayMetrics.density
        fun px(value: Dp) = (value.value * density).toInt()
        // Only as large as needed, so everything around it can still be touched.
        return WindowManager.LayoutParams(
            if (big) px(IslandSize.OpenWidth + 24.dp) else WindowManager.LayoutParams.WRAP_CONTENT,
            if (big) px(IslandSize.OpenHeight + 24.dp) else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = px(place.shift)
            y = px(place.top)
            title = "OG island"
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun remove() {
        open = false
        view?.let { runCatching { windows.removeView(it) } }
        view = null
        registry.currentState = Lifecycle.State.CREATED
    }

    fun destroy() {
        remove()
        registry.currentState = Lifecycle.State.DESTROYED
    }

    companion object {
        /** The locked Start shows the time itself, so the island stays small there. */
        @Volatile
        var startIsInFront = false

        private const val CLOSES_AFTER_MS = 5_000L
    }
}
