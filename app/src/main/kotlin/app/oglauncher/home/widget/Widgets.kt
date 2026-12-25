package app.oglauncher.home.widget

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Process
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import app.oglauncher.core.domain.tiles.TileSize
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** Our side of Android's widgets: which there are, and showing the chosen ones. */
@Singleton
class Widgets @Inject constructor(@param:ApplicationContext private val context: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    private val host = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?) = HoldableWidget(context)
    }

    /** Widgets update only while someone can see them. */
    fun listen(on: Boolean) {
        // Android throws if a widget's app died or sent too much at this very moment.
        runCatching { if (on) host.startListening() else host.stopListening() }.onFailure { Log.w(TAG, "listen $on", it) }
    }

    fun available(): List<AppWidgetProviderInfo> = manager.getInstalledProvidersForProfile(Process.myUserHandle()).filter {
        it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
            it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
    }

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)
    fun label(id: Int): String = info(id)?.loadLabel(context.packageManager).orEmpty()

    fun allocate(): Int = host.allocateAppWidgetId()
    fun delete(id: Int) = host.deleteAppWidgetId(id)
    fun view(activity: Context, id: Int, info: AppWidgetProviderInfo): AppWidgetHostView = host.createView(activity, id, info)

    fun configure(activity: Activity, id: Int, request: Int) = host.startAppWidgetConfigureActivityForResult(activity, id, 0, request, null)

    /** The smallest tile the widget says it fits in. */
    fun sizeFor(info: AppWidgetProviderInfo): TileSize {
        val density = context.resources.displayMetrics.density
        val width = info.minWidth / density
        val height = info.minHeight / density
        return if (height > 135) TileSize.HERO else if (width > 135) TileSize.WIDE else TileSize.MEDIUM
    }

    private companion object {
        const val HOST_ID = 7301
        const val TAG = "Widgets"
    }
}

/** Holding a widget edits its tile. The widget itself would otherwise keep every touch. */
class HoldableWidget(context: Context) : AppWidgetHostView(context) {
    var onHold: () -> Unit = {}
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var isHeld = false
    private val hold = Runnable {
        isHeld = true
        onHold()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isHeld = false
                downX = event.x
                downY = event.y
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) removeCallbacks(hold)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
        }
        if (isHeld) {
            // The finger now belongs to editing: the widget must not see a tap.
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        super.dispatchTouchEvent(event)
        // Without this, a widget with nothing to tap would never report how long it is held.
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        super.onDetachedFromWindow()
    }
}

/**
 * Adding takes up to three steps: Android asks whether we may show widgets, the widget may have settings of its
 * own, and only then it goes onto Start. Backing out of any of them leaves nothing behind.
 */
class WidgetAdder(private val activity: Activity, private val widgets: Widgets, private val onAdded: (id: Int, size: TileSize) -> Unit) {
    /** Survives the app being closed while another screen is open. */
    var pending = NONE

    @Suppress("DEPRECATION")
    fun add(info: AppWidgetProviderInfo) {
        drop()
        val id = widgets.allocate()
        pending = id
        if (widgets.manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) return configure()
        val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        runCatching { activity.startActivityForResult(ask, ASK) }.onFailure { drop() }
    }

    /** Returns false if the result belongs to someone else. */
    fun onResult(request: Int, result: Int): Boolean {
        if (request != ASK && request != CONFIGURE) return false
        when {
            result != Activity.RESULT_OK -> drop()
            request == ASK -> configure()
            else -> finish()
        }
        return true
    }

    private fun configure() {
        val info = widgets.info(pending) ?: return drop()
        val optional = AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL or AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
        if (info.configure == null || info.widgetFeatures and optional == optional) return finish()
        // If its settings cannot be opened, the widget may still work without them.
        runCatching { widgets.configure(activity, pending, CONFIGURE) }.onFailure { finish() }
    }

    private fun finish() {
        val id = pending
        pending = NONE
        if (id == NONE) return
        widgets.info(id)?.let { onAdded(id, widgets.sizeFor(it)) } ?: widgets.delete(id)
    }

    private fun drop() {
        if (pending != NONE) widgets.delete(pending)
        pending = NONE
    }

    companion object {
        const val NONE = -1
        private const val ASK = 7302
        private const val CONFIGURE = 7303
    }
}
