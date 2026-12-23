package app.oglauncher.home

import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.Turnstile
import app.oglauncher.home.applist.AppListScreen
import app.oglauncher.home.art.LocalAppArt
import app.oglauncher.home.focus.FocusActivity
import app.oglauncher.home.focus.LockedStart
import app.oglauncher.home.nav.OgNavBar
import app.oglauncher.home.nav.revealFromBottom
import app.oglauncher.home.start.StartScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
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
                OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme, state.settings.softTiles, state.settings.darkTiles) {
                    val lock by viewModel.lock.collectAsStateWithLifecycle()
                    val running = lock
                    if (running == null) Launcher(state, viewModel, homePresses) else Locked(state, running, viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.tryEmit(Unit)
    }
}

@Composable
private fun Locked(state: LauncherState, lock: RunningLock, viewModel: LauncherViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val actions = remember(context, view) { AppActions(context, view) }
    LifecycleResumeEffect(Unit) {
        viewModel.guard()
        onPauseOrDispose { }
    }
    LockedStart(
        lock, state.apps.filter { it.packageName in lock.allowed },
        onOpen = { actions.open(it) },
        onAskExit = { viewModel.askToExit() },
        onStay = { viewModel.stayLocked() },
        onEnd = { viewModel.endLock() },
    )
}

private const val START = 0
private const val APPS = 1
private const val REST_AFTER_MS = 40_000L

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
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var navBar by remember { mutableStateOf(false) }
    val live by viewModel.live.collectAsStateWithLifecycle()
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val ownNavBar = state.settings.ownNavBar

    fun open(app: AppRow) {
        if (opening) return
        opening = true
        navBar = false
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
        viewModel.refreshUsage()
        viewModel.guard()
        if (opening || turnstile.isAway) {
            opening = false
            scope.launch { turnstile.arrive() }
        }
        onPauseOrDispose { }
    }
    val window = LocalActivity.current?.window
    LifecycleResumeEffect(ownNavBar, window) {
        window?.let {
            val bars = WindowCompat.getInsetsController(it, it.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (ownNavBar) bars.hide(WindowInsetsCompat.Type.navigationBars()) else bars.show(WindowInsetsCompat.Type.navigationBars())
        }
        if (!ownNavBar) navBar = false
        onPauseOrDispose { }
    }

    LaunchedEffect(navBar) {
        // The same swipe also calls up Android's own bar for a moment. A temporary bar ignores "hide",
        // so make it a normal one first.
        if (navBar && window != null) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            delay(60)
            bars.show(WindowInsetsCompat.Type.navigationBars())
            delay(60)
            bars.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    fun goToStart() {
        editing = null
        scope.launch { if (pager.currentPage != START) pager.animateScrollToPage(START) else startScroll.animateScrollTo(0) }
    }
    val currentOwnNavBar by rememberUpdatedState(ownNavBar)
    LaunchedEffect(homePresses) {
        homePresses.collect {
            // With gestures, a swipe from the bottom edge reaches us as a Home press.
            val alreadyHome = resumedOnStart(pager.currentPage, startScroll.value, editing)
            if (currentOwnNavBar && alreadyHome) navBar = true
            goToStart()
        }
    }
    // Start is the bottom of the stack: Back must never leave it.
    BackHandler { if (pager.currentPage != START) scope.launch { pager.animateScrollToPage(START) } }
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    // Live tiles rest when nobody has touched the phone for a while, or when it is saving power.
    var touches by remember { mutableIntStateOf(0) }
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(touches, resumed) {
        awake = resumed && !context.getSystemService(PowerManager::class.java).isPowerSaveMode
        delay(REST_AFTER_MS)
        awake = false
    }

    Box(
        Modifier.fillMaxSize().background(Og.colors.background)
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); touches++ } }
            .revealFromBottom(ownNavBar) { navBar = true },
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            when (page) {
                START -> StartScreen(
                    state, live,
                    active = resumed && pager.currentPage == START && !turnstile.isAway,
                    awake = awake,
                    startScroll, editing, { editing = it }, turnstile,
                    onOpen = ::open,
                    onUnpin = { viewModel.unpin(it) },
                    onResize = { viewModel.resize(it) },
                    onReorder = { viewModel.reorder(it) },
                    onShowApps = { scope.launch { pager.animateScrollToPage(APPS) } },
                )
                APPS -> AppListScreen(
                    state, list, turnstile,
                    isShown = pager.currentPage == APPS,
                    query = query,
                    onQuery = { query = it },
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
                    onLimit = { context.startActivity(FocusActivity.limitIntent(context, it.packageName)) },
                )
            }
        }
        OgNavBar(
            visible = navBar && ownNavBar,
            onHide = { navBar = false },
            onBack = { back?.onBackPressed() },
            onStart = {
                navBar = false
                goToStart()
            },
            onSearch = {
                navBar = false
                editing = null
                scope.launch {
                    pager.animateScrollToPage(APPS)
                    query = ""
                }
            },
            Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun resumedOnStart(page: Int, scroll: Int, editing: String?) = page == START && scroll == 0 && editing == null
