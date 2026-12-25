package app.oglauncher.home.focus

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.LimitRepository
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.SystemApps
import app.oglauncher.core.data.SystemRole
import app.oglauncher.core.data.UsageRepository
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.design.OnBlock
import app.oglauncher.core.design.block
import app.oglauncher.core.design.tilt
import app.oglauncher.core.domain.apps.AppIndex
import app.oglauncher.core.domain.limits.LimitStage
import app.oglauncher.core.domain.limits.LimitStatus
import app.oglauncher.core.domain.lock.LockSummary
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.home.MainActivity
import app.oglauncher.home.R
import app.oglauncher.home.art.AppArtLoader
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.LocalAppArt
import app.oglauncher.home.art.rememberAppArt
import app.oglauncher.home.live.LiveStore
import app.oglauncher.home.live.OgNotificationListener
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FocusState(
    val settings: OgSettings = OgSettings(),
    val apps: List<AppRow> = emptyList(),
    val allowed: Set<String> = emptySet(),
    val lock: RunningLock? = null,
    val statuses: List<LimitStatus> = emptyList(),
    val summary: LockSummary = LockSummary(0, 0, 0),
)

@HiltViewModel
class FocusViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val live: LiveStore,
    apps: AppRepository,
    private val locks: LockRepository,
    private val limits: LimitRepository,
    private val usage: UsageRepository,
    private val systemApps: SystemApps,
    val art: AppArtLoader,
) : ViewModel() {
    val always: Set<String> by lazy { systemApps.alwaysAllowed() }

    val state = combine(
        combine(settings.settings, apps.installed, ::Pair),
        locks.allowed, locks.running, limits.statuses(LocalDate.now()), locks.summary,
    ) { (options, installed), allowed, lock, statuses, summary ->
        FocusState(options, AppIndex.group(installed) { it.label }.flatMap { it.items }, allowed, lock, statuses, summary)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusState())

    fun callsAreSafe() = systemApps.callsAreSafe()
    fun usageAllowed() = usage.isAllowed()
    fun refresh() = viewModelScope.launch { usage.refresh() }
    fun allow(app: AppRow, on: Boolean) = viewModelScope.launch { locks.setAllowed(app.packageName, on) }

    val musicApp: String? by lazy { systemApps.packageFor(SystemRole.MUSIC) }

    /** Turning it on also allows the music app, or there would be nothing to play. */
    fun setPlayer(on: Boolean) = viewModelScope.launch {
        settings.setLockPlayer(on)
        if (on) (listOfNotNull(live.track.value?.packageName) + live.playing.value.keys + listOfNotNull(musicApp)).firstOrNull()?.let { locks.setAllowed(it, true) }
    }

    fun startLock(minutes: Int, then: () -> Unit) = viewModelScope.launch {
        locks.start(minutes * 60_000L)
        GuardService.ensure(context)
        then()
    }

    fun saveLimit(packageName: String?, minutes: Int, days: Set<DayOfWeek>, block: Boolean) = viewModelScope.launch {
        limits.save(packageName, minutes, days, block)
        GuardService.ensure(context)
    }

    fun deleteLimit(id: Long) = viewModelScope.launch { limits.delete(id) }
}

@AndroidEntryPoint
class FocusActivity : ComponentActivity() {
    private val viewModel: FocusViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val limitFor = intent.getStringExtra(LIMIT_FOR)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = state.settings.lightTheme
                isAppearanceLightNavigationBars = state.settings.lightTheme
            }
            CompositionLocalProvider(LocalAppArt provides viewModel.art) {
                OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme, state.settings.softTiles, TileStyle.named(state.settings.tileStyle)) {
                    FocusScreen(state, viewModel, limitFor)
                }
            }
        }
    }

    companion object {
        private const val LIMIT_FOR = "limit_for"
        fun limitIntent(context: Context, packageName: String): Intent =
            Intent(context, FocusActivity::class.java).putExtra(LIMIT_FOR, packageName).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** What is being edited: a limit for an app, or for the whole phone when [packageName] is null. */
private data class Editing(val packageName: String?)

@Composable
private fun FocusScreen(state: FocusState, model: FocusViewModel, limitFor: String?) {
    var editing by remember { mutableStateOf(limitFor?.let(::Editing)) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = editing != null || choosing) { if (editing != null) editing = null else choosing = false }

    Column(Modifier.fillMaxSize().background(Og.colors.background).statusBarsPadding()) {
        BasicText(stringResource(R.string.focus_header), Modifier.padding(start = Og.wp(24), top = Og.wp(12)), style = Og.text(20f, FontWeight.SemiBold))
        val target = editing
        when {
            target != null -> LimitEditor(state, target.packageName, model) { editing = null; choosing = false }
            choosing -> ChooseApp(state) { editing = Editing(it) }
            else -> {
                val pager = rememberPagerState(if (limitFor != null) 1 else 0) { 2 }
                val scope = rememberCoroutineScope()
                Row(Modifier.padding(start = Og.wp(22)), Arrangement.spacedBy(Og.wp(22))) {
                    listOf(R.string.lock_tab, R.string.limits_tab).forEachIndexed { page, name ->
                        BasicText(
                            stringResource(name),
                            Modifier.clickable(remember { MutableInteractionSource() }, null) { scope.launch { pager.animateScrollToPage(page) } },
                            style = Og.text(56f, FontWeight.Light, if (pager.currentPage == page) Og.colors.foreground else Og.colors.disabledText),
                        )
                    }
                }
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    if (page == 0) LockPage(state, model) else LimitsPage(state, { choosing = true }, { editing = Editing(it) })
                }
            }
        }
    }
}

private val pagePadding @Composable get() = PaddingValues(Og.wp(24), Og.wp(10), Og.wp(24), 72.dp)

// ---- lock ----

@Composable
private fun LockPage(state: FocusState, model: FocusViewModel) {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var ready by remember { mutableStateOf(false) }
    val lock = state.lock
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding) {
        if (lock != null) {
            item {
                BasicText(stringResource(R.string.locked_title), style = Og.text(23f, color = Og.colors.subtle))
                Countdown(lock, 88f)
                WideButton(stringResource(R.string.back_to_start), { context.startActivity(Intent(context, MainActivity::class.java)) }, Modifier.padding(top = Og.wp(18)))
            }
            return@LazyColumn
        }
        item {
            if (state.summary.completed > 0) Summary(state.summary)
            BasicText(clock(minutes * 60_000L).takeIf { minutes > 5 } ?: "5m", style = Og.text(88f, FontWeight.Light, Og.colors.symbol(null)))
            Choices(listOf(5, 15, 25, 45, 60, 90, 120, 240), minutes, ::lengthName) { minutes = it }
            PlayerSwitch(state.settings.lockPlayer) { model.setPlayer(it) }
            Requirements(model, state.settings.lockPlayer) { ready = it }
            WideButton(
                stringResource(R.string.start_lock),
                { model.startLock(minutes) { context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                Modifier.padding(top = Og.wp(20)), filled = true, enabled = ready,
            )
            BasicText(stringResource(R.string.lock_honest), Modifier.padding(top = Og.wp(14)), style = Og.text(18f, color = Og.colors.subtle))
            BasicText(stringResource(R.string.allowed_apps), Modifier.padding(top = Og.wp(34), bottom = Og.wp(4)), style = Og.text(34f, FontWeight.Light))
            BasicText(stringResource(R.string.allowed_help), Modifier.padding(bottom = Og.wp(14)), style = Og.text(18f, color = Og.colors.subtle))
        }
        items(state.apps.filter { it.packageName !in model.always }, key = { it.key }) { app ->
            CheckLine(app, app.packageName in state.allowed) { model.allow(app, it) }
        }
    }
}

@Composable
private fun Summary(summary: LockSummary) {
    Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(14)).tileSurface().padding(Og.wp(16)), Arrangement.SpaceBetween) {
        listOf(
            summary.completed.toString() to stringResource(R.string.locks_done),
            UsageSummary.duration(summary.minutes * 60_000L) to stringResource(R.string.time_focused),
            summary.streakDays.toString() to stringResource(R.string.day_streak),
        ).forEach { (value, label) ->
            Column {
                BasicText(value, style = Og.text(34f, FontWeight.Light, Og.colors.symbol(null)))
                BasicText(label, style = Og.text(16f, color = Og.colors.onTileSubtle))
            }
        }
    }
}

/** Lists only what is still missing, each with the way to fix it. */
@Composable
fun Requirements(model: FocusViewModel, player: Boolean = false, onReady: (Boolean) -> Unit) {
    val context = LocalContext.current
    val roles = remember { context.getSystemService(RoleManager::class.java) }
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose { }
    }
    val askHome = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { checks++ }
    val askNotices = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { checks++ }

    val home = remember(checks) { roles.isRoleHeld(RoleManager.ROLE_HOME) }
    val usage = remember(checks) { model.usageAllowed() }
    val calls = remember(checks) { model.callsAreSafe() }
    val notices = remember(checks) { FocusNotices.allowed(context) }
    val battery = remember(checks) { power.isIgnoringBatteryOptimizations(context.packageName) }
    val music = remember(checks) { OgNotificationListener.isAllowed(context) }
    onReady(home && usage && calls)

    Column(Modifier.padding(top = Og.wp(18)), Arrangement.spacedBy(Og.wp(10))) {
        if (!calls) BasicText(stringResource(R.string.need_phone), style = Og.text(20f, color = Og.colors.symbol(null)))
        if (!home) Need(R.string.need_home) { askHome.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
        if (!usage) Need(R.string.need_usage) { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        if (!notices && Build.VERSION.SDK_INT >= 33) Need(R.string.need_notices) { askNotices.launch(Manifest.permission.POST_NOTIFICATIONS) }
        if (!Settings.canDrawOverlays(context)) Need(R.string.need_island) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)))
        }
        if (player && !music) Need(R.string.need_music) { OgNotificationListener.openAccess(context) }
        if (!battery) Need(R.string.need_battery) {
            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                .onFailure { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
        }
    }
}

@Composable
private fun Need(text: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tilt().tileSurface().clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(Og.wp(16), Og.wp(12)),
        Arrangement.spacedBy(Og.wp(12)), Alignment.CenterVertically,
    ) {
        BasicText(stringResource(text), Modifier.weight(1f), style = Og.text(20f, color = Og.colors.onTile))
        Image(painterResource(DesignR.drawable.ic_og_arrow_right), null, Modifier.size(Og.wp(22)), colorFilter = ColorFilter.tint(Og.colors.symbol(null)))
    }
}

@Composable
fun CheckLine(app: AppRow, on: Boolean, onChange: (Boolean) -> Unit) {
    val art = rememberAppArt(app)
    Row(
        Modifier.fillMaxWidth().toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Checkbox, onValueChange = onChange).padding(bottom = Og.wp(12)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnBlock { Box(Modifier.size(Og.wp(52)).block(art?.block)) { AppSymbol(art, Og.wp(32)) } }
        BasicText(app.label, Modifier.weight(1f).padding(horizontal = Og.wp(16)), style = Og.text(26f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier.size(Og.wp(30)).clip(Og.shape).then(if (on) Modifier.background(Og.colors.accent) else Modifier.border(Og.wp(2.5f), Og.colors.subtle, Og.shape)),
            Alignment.Center,
        ) { if (on) Image(painterResource(DesignR.drawable.ic_og_check), null, Modifier.size(Og.wp(22))) }
    }
}

/** A few large buttons, one of them chosen. */
@Composable
fun <T> Choices(options: List<T>, chosen: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.padding(top = Og.wp(8)), Arrangement.spacedBy(Og.wp(10))) {
        options.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Og.wp(10))) {
                row.forEach { option ->
                    val on = option == chosen
                    Box(
                        Modifier.weight(1f).tilt().clip(Og.shape).background(if (on) Og.colors.accent else Og.colors.tile)
                            .clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onPick(option) }
                            .semantics { selected = on }.padding(vertical = Og.wp(13)),
                        Alignment.Center,
                    ) { BasicText(label(option), style = Og.text(21f, FontWeight.SemiBold, if (on) Color.White else Og.colors.onTile)) }
                }
            }
        }
    }
}

// ---- limits ----

@Composable
private fun LimitsPage(state: FocusState, onAdd: () -> Unit, onEdit: (String?) -> Unit) {
    val byPackage = remember(state.apps) { state.apps.associateBy { it.packageName } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(Og.wp(12))) {
        if (state.statuses.isEmpty()) item { BasicText(stringResource(R.string.limits_empty), style = Og.text(23f, color = Og.colors.subtle)) }
        items(state.statuses, key = { it.rule.id }) { status -> LimitLine(status, status.rule.packageName?.let(byPackage::get)) { onEdit(status.rule.packageName) } }
        item {
            Column(Modifier.padding(top = Og.wp(8)), Arrangement.spacedBy(Og.wp(12))) {
                WideButton(stringResource(R.string.add_app_limit), onAdd, filled = true)
                if (state.statuses.none { it.rule.packageName == null }) WideButton(stringResource(R.string.add_phone_limit), { onEdit(null) })
            }
        }
    }
}

@Composable
private fun LimitLine(status: LimitStatus, app: AppRow?, onClick: () -> Unit) {
    val hot = status.stage != LimitStage.CLEAR
    Column(Modifier.fillMaxWidth().tilt().tileSurface().clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(Og.wp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (app != null) Box(Modifier.size(Og.wp(34))) { AppSymbol(rememberAppArt(app), Og.wp(30)) }
            BasicText(
                app?.label ?: status.rule.packageName ?: stringResource(R.string.whole_phone),
                Modifier.weight(1f).padding(horizontal = if (app != null) Og.wp(12) else Og.wp(0)),
                style = Og.text(25f, color = Og.colors.onTile), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            BasicText(UsageSummary.duration(status.leftMs), style = Og.text(25f, color = if (hot) Og.colors.symbol(null) else Og.colors.onTile))
        }
        Box(Modifier.padding(vertical = Og.wp(10)).fillMaxWidth().clip(Og.shape).background(Og.colors.onTile.copy(alpha = 0.1f))) {
            Box(Modifier.fillMaxWidth((status.usedMs.toFloat() / status.allowedMs).coerceIn(0.005f, 1f)).background(Og.colors.symbol(null)).padding(vertical = Og.wp(3)))
        }
        BasicText(
            stringResource(R.string.limit_used, UsageSummary.duration(status.usedMs), UsageSummary.duration(status.allowedMs)) + "  " +
                stringResource(if (status.rule.block) R.string.then_blocks else R.string.then_warns),
            style = Og.text(17f, color = Og.colors.onTileSubtle),
        )
    }
}

@Composable
private fun ChooseApp(state: FocusState, onPick: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding) {
        item { BasicText(stringResource(R.string.choose_app), Modifier.padding(bottom = Og.wp(16)), style = Og.text(48f, FontWeight.Light)) }
        items(state.apps, key = { it.key }) { app ->
            Row(
                Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) { onPick(app.packageName) }.tilt().padding(bottom = Og.wp(12)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(Og.wp(52)).tileSurface()) { AppSymbol(rememberAppArt(app), Og.wp(32)) }
                BasicText(app.label, Modifier.padding(start = Og.wp(16)), style = Og.text(26f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LimitEditor(state: FocusState, packageName: String?, model: FocusViewModel, onDone: () -> Unit) {
    val old = state.statuses.firstOrNull { it.rule.packageName == packageName }?.rule
    var minutes by remember(old) { mutableIntStateOf(old?.minutes ?: if (packageName == null) 180 else 30) }
    var days by remember(old) { mutableStateOf(old?.days ?: DayOfWeek.entries.toSet()) }
    var block by remember(old) { mutableStateOf(old?.block ?: false) }
    val name = if (packageName == null) stringResource(R.string.whole_phone) else state.apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding) {
        item {
            BasicText(name, style = Og.text(48f, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().padding(top = Og.wp(8)), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Step("−", stringResource(R.string.less)) { minutes = (minutes - step(minutes - 1)).coerceAtLeast(1) }
                BasicText(UsageSummary.duration(minutes * 60_000L), style = Og.text(64f, FontWeight.Light, Og.colors.symbol(null)))
                Step("+", stringResource(R.string.more)) { minutes = (minutes + step(minutes)).coerceAtMost(12 * 60) }
            }
            BasicText(stringResource(R.string.limit_days), Modifier.padding(top = Og.wp(22), bottom = Og.wp(10)), style = Og.text(20f, color = Og.colors.subtle))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Og.wp(7))) {
                DayOfWeek.entries.forEach { day ->
                    val on = day in days
                    val full = day.getDisplayName(TextStyle.FULL, locale)
                    Box(
                        Modifier.weight(1f).clip(Og.shape).background(if (on) Og.colors.accent else Og.colors.tile)
                            .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Checkbox) { days = if (it) days + day else days - day }
                            .semantics { contentDescription = full }.padding(vertical = Og.wp(13)),
                        Alignment.Center,
                    ) { BasicText(day.getDisplayName(TextStyle.NARROW, locale), style = Og.text(20f, FontWeight.SemiBold, if (on) Color.White else Og.colors.onTile)) }
                }
            }
            BasicText(stringResource(R.string.limit_then), Modifier.padding(top = Og.wp(22)), style = Og.text(20f, color = Og.colors.subtle))
            val warn = stringResource(R.string.only_warn)
            val stop = stringResource(R.string.block_it)
            Choices(listOf(false, true), block, { if (it) stop else warn }) { block = it }
            BasicText(stringResource(if (block) R.string.block_help else R.string.warn_help), Modifier.padding(top = Og.wp(10), bottom = Og.wp(22)), style = Og.text(18f, color = Og.colors.subtle))
            Column(verticalArrangement = Arrangement.spacedBy(Og.wp(12))) {
                WideButton(stringResource(R.string.save), { model.saveLimit(packageName, minutes, days, block); onDone() }, filled = true, enabled = days.isNotEmpty())
                if (old != null) WideButton(stringResource(R.string.remove_limit), { model.deleteLimit(old.id); onDone() })
            }
        }
    }
}

/** Small steps for short limits, larger ones for long. */
private fun step(minutes: Int) = when {
    minutes < 5 -> 1
    minutes < 60 -> 5
    else -> 15
}

@Composable
private fun Step(sign: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(Og.wp(64)).tilt().tileSurface().clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        Alignment.Center,
    ) { BasicText(sign, style = Og.text(36f, color = Og.colors.onTile)) }
}
