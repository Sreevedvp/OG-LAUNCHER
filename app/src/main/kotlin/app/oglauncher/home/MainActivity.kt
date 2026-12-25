package app.oglauncher.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.data.db.FolderRow
import app.oglauncher.core.data.db.WidgetKey
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.domain.tiles.TileSize
import app.oglauncher.core.design.Turnstile
import app.oglauncher.home.applist.AppListScreen
import app.oglauncher.home.art.LocalAppArt
import app.oglauncher.home.focus.FocusActivity
import app.oglauncher.home.focus.LockPlayer
import app.oglauncher.home.focus.LockSheet
import app.oglauncher.home.focus.LockedStart
import app.oglauncher.home.hub.HubButtons
import app.oglauncher.home.hub.HubHost
import app.oglauncher.home.live.OgNotificationListener
import app.oglauncher.home.safety.SafeHome
import app.oglauncher.home.safety.SafeMode
import app.oglauncher.home.start.AddWidget
import app.oglauncher.home.start.ChooseFolder
import app.oglauncher.home.start.FLOATING_ROOM
import app.oglauncher.home.start.FloatingDock
import app.oglauncher.home.start.FolderSheet
import app.oglauncher.home.start.StartScreen
import app.oglauncher.home.stats.StatsActivity
import app.oglauncher.home.widget.WidgetAdder
import app.oglauncher.home.widget.WidgetSheet
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val adder by lazy { WidgetAdder(this, viewModel.widgets, viewModel::pinWidget) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (SafeMode.isOn(this)) {
            setContent {
                OgTheme(Accent.named(null), light = false, soft = true, TileStyle.DARK) {
                    SafeHome { freshStart ->
                        SafeMode.leave(this, freshStart)
                        // A new process, so nothing from before is still open.
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        Runtime.getRuntime().exit(0)
                    }
                }
            }
            return
        }
        savedInstanceState?.let { adder.pending = it.getInt(PENDING_WIDGET, WidgetAdder.NONE) }
        if (SafeMode.historyWasReplaced) {
            SafeMode.historyWasReplaced = false
            Toast.makeText(this, R.string.history_replaced, Toast.LENGTH_LONG).show()
        }
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val lock by viewModel.lock.collectAsStateWithLifecycle()
            // The locked screen is always black.
            val light = state.settings.lightTheme && lock == null
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
            CompositionLocalProvider(LocalAppArt provides viewModel.art) {
                OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme, state.settings.softTiles, TileStyle.named(state.settings.tileStyle)) {
                    val running = lock
                    if (running == null) {
                        Launcher(state, viewModel, homePresses, adder::add)
                    } else {
                        // Black whatever the theme: a dark pixel costs an OLED screen almost nothing.
                        OgTheme(Accent.named(state.settings.accent), light = false, soft = state.settings.softTiles, TileStyle.DARK) {
                            Locked(state, running, viewModel, homePresses)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!SafeMode.isOn(this)) viewModel.widgets.listen(true)
    }

    override fun onStop() {
        super.onStop()
        if (!SafeMode.isOn(this)) viewModel.widgets.listen(false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!SafeMode.isOn(this)) outState.putInt(PENDING_WIDGET, adder.pending)
    }

    // Widget settings screens can only be opened the old way.
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (SafeMode.isOn(this) || !adder.onResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.tryEmit(Unit)
    }
}

private const val PENDING_WIDGET = "pending_widget"
private const val START = 0
private const val APPS = 1
private const val REST_AFTER_MS = 40_000L

@Composable
private fun Locked(state: LauncherState, lock: RunningLock, viewModel: LauncherViewModel, homePresses: SharedFlow<Unit>) {
    val context = LocalContext.current
    val view = LocalView.current
    val actions = remember(context, view) { AppActions(context, view) }
    var hub by remember { mutableStateOf(false) }
    var lockSheet by remember { mutableStateOf(false) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var filing by remember { mutableStateOf<String?>(null) }
    var heroShowsLock by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LifecycleResumeEffect(Unit) {
        viewModel.guard()
        onPauseOrDispose { }
    }
    LaunchedEffect(homePresses) { homePresses.collect { hub = false } }
    HubHost(
        state.settings.ownNavBar, hub, { hub = it }, viewModel.liveStore, state.apps,
        buttons = null, canPullDown = { scroll.value == 0 },
    ) {
        LockedStart(
            lock, state.apps.filter { it.packageName in lock.allowed || it.packageName in viewModel.essentials },
            scroll,
            player = if (state.settings.lockPlayer) ({ MusicPlayer(state, lock, viewModel, actions) }) else null,
            onOpen = { actions.open(it) },
            onAskExit = { viewModel.askToExit() },
            onStay = { viewModel.stayLocked() },
            onEnd = { viewModel.endLock() },
        )
    }
}

@Composable
private fun Launcher(state: LauncherState, viewModel: LauncherViewModel, homePresses: SharedFlow<Unit>, onAddWidget: (AppWidgetProviderInfo) -> Unit) {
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
    var hub by remember { mutableStateOf(false) }
    var lockSheet by remember { mutableStateOf(false) }
    var widgetSheet by remember { mutableStateOf(false) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var filing by remember { mutableStateOf<String?>(null) }
    var heroShowsLock by remember { mutableStateOf(false) }
    val live by viewModel.live.collectAsStateWithLifecycle()
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)

    fun open(app: AppRow) {
        // A widget handles its own taps.
        if (WidgetKey.idOf(app.key) != null) return
        if (FolderRow.isKey(app.key)) {
            folder = app.key
            return
        }
        if (opening) return
        opening = true
        hub = false
        scope.launch {
            turnstile.leave(app.key)
            // The big tile leads to the page it is showing.
            val isLockTime = heroShowsLock && state.tiles.any { it.app.key == app.key && it.size == TileSize.HERO }
            val opened = if (isLockTime) actions.start(StatsActivity.lockIntent(context)) else actions.open(app)
            if (!opened) {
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

    fun goToStart() {
        editing = null
        scope.launch { if (pager.currentPage != START) pager.animateScrollToPage(START) else startScroll.animateScrollTo(0) }
    }
    LaunchedEffect(homePresses) {
        homePresses.collect {
            if (hub || lockSheet || widgetSheet || folder != null || filing != null) {
                folder = null
                filing = null
                widgetSheet = false
                hub = false
                lockSheet = false
            } else {
                goToStart()
            }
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

    // A new widget lands at the end, which may be out of sight.
    var settled by rememberSaveable { mutableStateOf(false) }
    val widgetCount = state.tiles.count { it.widgetId != null }
    var knownWidgets by rememberSaveable { mutableIntStateOf(widgetCount) }
    LaunchedEffect(widgetCount, state.loaded) {
        if (!state.loaded) return@LaunchedEffect
        if (settled && widgetCount == knownWidgets + 1) {
            delay(MotionSpec.MOVE_MS.toLong())
            startScroll.animateScrollTo(startScroll.maxValue)
        }
        knownWidgets = widgetCount
        settled = true
    }

    HubHost(
        state.settings.ownNavBar, hub, { hub = it }, viewModel.liveStore, state.apps,
        HubButtons(
            onBack = { back?.onBackPressed() },
            onStart = ::goToStart,
            onSearch = {
                editing = null
                scope.launch {
                    pager.animateScrollToPage(APPS)
                    query = ""
                }
            },
        ),
        canPullDown = { pager.currentPage == START && startScroll.value == 0 && editing == null && !opening && !lockSheet && !widgetSheet && folder == null && filing == null },
    ) {
        HorizontalPager(
            pager,
            Modifier.fillMaxSize()
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); touches++ } },
            beyondViewportPageCount = 1,
        ) { page ->
            when (page) {
                START -> Box(Modifier.fillMaxSize()) {
                    StartScreen(
                        state, live,
                        active = resumed && pager.currentPage == START && !turnstile.isAway && !hub,
                        awake = awake,
                        startScroll, editing, { editing = it }, turnstile,
                        onOpen = ::open,
                        onUnpin = { viewModel.unpin(it) },
                        onResize = { viewModel.resize(it) },
                        onReorder = { viewModel.reorder(it) },
                        onFolder = { filing = it.app.key },
                        widgets = viewModel.widgets,
                        onHeroFace = { heroShowsLock = it },
                    ) {
                        Spacer(Modifier.height(FLOATING_ROOM))
                    }
                    // Tiles scroll away below the status bar, not through its clock and symbols.
                    Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Og.colors.background))
                    AddWidget(editing != null, {
                        editing = null
                        widgetSheet = true
                    }, Modifier.align(Alignment.BottomCenter))
                    FloatingDock(
                        startScroll, shown = editing == null && !turnstile.isAway,
                        { lockSheet = true }, { hub = true }, { scope.launch { pager.animateScrollToPage(APPS) } }, Modifier.align(Alignment.BottomCenter),
                    )
                }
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
        LockSheet(lockSheet) { lockSheet = false }
        WidgetSheet(widgetSheet, viewModel.widgets, { widgetSheet = false }) {
            widgetSheet = false
            onAddWidget(it)
        }
        val folderName = stringResource(R.string.folder)
        FolderSheet(
            state.tiles.firstOrNull { it.app.key == folder }, state.groups.flatMap { it.items }, onClose = { folder = null },
            onOpen = { app ->
                folder = null
                open(app)
            },
            onRename = { name -> folder?.let { viewModel.renameFolder(it, name) } },
            onAdd = { app -> folder?.let { viewModel.putInFolder(app, it) } },
            onTakeOut = { app -> folder?.let { viewModel.takeOut(app, it) } },
        )
        ChooseFolder(
            state.tiles.firstOrNull { it.app.key == filing }, state.tiles.filter { it.isFolder }, onClose = { filing = null },
            onNew = { tile ->
                viewModel.createFolder(folderName, tile.app.key)
                filing = null
                editing = null
            },
            onPick = { tile, target ->
                viewModel.putInFolder(tile.app, target.app.key)
                filing = null
                editing = null
            },
        )
    }
}

@Composable
private fun MusicPlayer(state: LauncherState, lock: RunningLock, viewModel: LauncherViewModel, actions: AppActions) {
    val track by viewModel.liveStore.track.collectAsStateWithLifecycle()
    val played by viewModel.liveStore.playing.collectAsStateWithLifecycle()
    // Only a music app that may be used during this lock can be opened.
    val names = listOfNotNull(track?.packageName) + played.keys + listOfNotNull(viewModel.musicApp)
    val app = names.firstNotNullOfOrNull { name -> state.apps.firstOrNull { it.packageName == name && name in lock.allowed } }
    val context = LocalContext.current
    var canSee by remember { mutableStateOf(OgNotificationListener.isAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        canSee = OgNotificationListener.isAllowed(context)
        onPauseOrDispose { }
    }
    LockPlayer(track, canSee, viewModel.liveStore::press, app?.let { { actions.open(it) } })
}
