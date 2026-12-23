package app.oglauncher.home.hub

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElementIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Og
import app.oglauncher.home.live.LiveStore
import kotlinx.coroutines.delay

/** Space for the camera, and for the status bar whenever it is there. */
@Composable
fun Modifier.belowCamera(): Modifier =
    windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))

/**
 * Hides Android's status bar around [content] and puts the hub in its place. With button navigation the
 * navigation bar goes too, and the hub also opens with a swipe up from the bottom edge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HubHost(
    enabled: Boolean,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    store: LiveStore,
    apps: List<AppRow>,
    buttons: HubButtons?,
    /** Whether pulling down may open the hub right now, which is when nothing above can be scrolled to. */
    canPullDown: () -> Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val window = LocalActivity.current?.window
    // With gestures the bottom edge belongs to Android: a swipe there goes Home. We leave it alone.
    val gestures = WindowInsets.tappableElementIgnoringVisibility.getBottom(LocalDensity.current) == 0
    val hidden = if (gestures) WindowInsetsCompat.Type.statusBars() else WindowInsetsCompat.Type.systemBars()
    LifecycleResumeEffect(enabled, window, gestures) {
        window?.let {
            val bars = WindowCompat.getInsetsController(it, it.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.show(WindowInsetsCompat.Type.systemBars())
            if (enabled) bars.hide(hidden)
        }

        onPauseOrDispose { onOpen(false) }
    }
    LaunchedEffect(open) {
        // The swipe that opens the hub also calls up Android's bars for a moment. Temporary bars ignore
        // "hide", so make them normal ones first.
        if (open && enabled && !gestures && window != null) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            delay(60)
            bars.show(WindowInsetsCompat.Type.systemBars())
            delay(60)
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    Box(
        Modifier.fillMaxSize().background(Og.colors.background)
            .revealFromBottom(enabled && !gestures) { onOpen(true) }
            .revealByPullingDown(enabled, canPullDown) { onOpen(true) },
    ) {
        content()
        run {
            val notices by store.notices.collectAsStateWithLifecycle()
            val connected by store.connected.collectAsStateWithLifecycle()
            val byPackage = remember(apps) { apps.associateBy { it.packageName } }
            Hub(open, { onOpen(false) }, notices, connected, byPackage::get, store::dismiss, store::dismissAll, buttons)
        }
    }
}
