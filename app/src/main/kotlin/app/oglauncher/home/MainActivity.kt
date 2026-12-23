package app.oglauncher.home

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.Turnstile
import app.oglauncher.home.applist.AppListScreen
import app.oglauncher.home.art.LocalAppArt
import app.oglauncher.home.start.StartScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = state.settings.lightTheme
                isAppearanceLightNavigationBars = state.settings.lightTheme
            }
            CompositionLocalProvider(LocalAppArt provides viewModel.art) {
                OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme) {
                    Launcher(state, viewModel, homePresses)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.tryEmit(Unit)
    }
}

private const val START = 0
private const val APPS = 1

@Composable
private fun Launcher(state: LauncherState, viewModel: LauncherViewModel, homePresses: SharedFlow<Unit>) {
    val context = LocalContext.current
    val view = LocalView.current
    val actions = remember(context, view) { AppActions(context, view) }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { 2 }
    val startScroll = rememberScrollState()
    val list = rememberLazyListState()
    val turnstile = remember { Turnstile() }
    var opening by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    fun open(app: AppRow) {
        if (opening) return
        opening = true
        scope.launch {
            turnstile.leave(app.key)
            if (!actions.open(app)) {
                turnstile.arrive()
                opening = false
            }
        }
    }

    // Coming back from an app: swing the page in again.
    LifecycleResumeEffect(Unit) {
        if (opening || turnstile.isAway) {
            opening = false
            scope.launch { turnstile.arrive() }
        }
        onPauseOrDispose { }
    }
    LaunchedEffect(homePresses) {
        homePresses.collect {
            editing = null
            if (pager.currentPage != START) pager.animateScrollToPage(START) else startScroll.animateScrollTo(0)
        }
    }
    // Start is the bottom of the stack: Back must never leave it.
    BackHandler { if (pager.currentPage != START) scope.launch { pager.animateScrollToPage(START) } }

    HorizontalPager(pager, Modifier.fillMaxSize().background(Og.colors.background), beyondViewportPageCount = 1) { page ->
        when (page) {
            START -> StartScreen(
                state, startScroll, editing, { editing = it }, turnstile,
                onOpen = ::open,
                onUnpin = { viewModel.unpin(it) },
                onResize = { viewModel.resize(it) },
                onShowApps = { scope.launch { pager.animateScrollToPage(APPS) } },
            )
            APPS -> AppListScreen(
                state, list, turnstile,
                isShown = pager.currentPage == APPS,
                onOpen = ::open,
                onPin = { app ->
                    viewModel.pin(app)
                    scope.launch {
                        pager.animateScrollToPage(START)
                        startScroll.animateScrollTo(startScroll.maxValue)
                    }
                },
                onUninstall = { actions.uninstall(it) },
                onInfo = { actions.showInfo(it) },
            )
        }
    }
}
