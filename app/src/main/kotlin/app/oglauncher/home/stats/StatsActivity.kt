package app.oglauncher.home.stats

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.UsageRepository
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.design.OnBlock
import app.oglauncher.core.design.block
import app.oglauncher.core.design.tilt
import app.oglauncher.core.domain.usage.AppUsage
import app.oglauncher.core.domain.usage.DayUsage
import app.oglauncher.core.domain.usage.PeriodUsage
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.core.domain.lock.LockSummary
import app.oglauncher.core.domain.week.LockRecord
import app.oglauncher.core.domain.week.WeekReview
import app.oglauncher.core.domain.week.recordedSince
import app.oglauncher.home.R
import app.oglauncher.home.art.AppArtLoader
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.LocalAppArt
import app.oglauncher.home.art.rememberAppArt
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StatsState(
    val settings: OgSettings = OgSettings(),
    val allowed: Boolean = true,
    val days: List<DayUsage> = emptyList(),
    val apps: Map<String, AppRow> = emptyMap(),
    val recordingSince: LocalDate? = null,
    /** Thirty days, today last. */
    val month: List<DayUsage> = emptyList(),
    val review: WeekReview? = null,
    val locks: List<LockRecord> = emptyList(),
    val focus: LockSummary = LockSummary(0, 0, 0),
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val usage: UsageRepository,
    apps: AppRepository,
    locks: LockRepository,
    settings: SettingsRepository,
    val art: AppArtLoader,
) : ViewModel() {
    private val allowed = MutableStateFlow(usage.isAllowed())
    private val today = LocalDate.now()

    val state = combine(
        settings.settings, allowed, usage.days(today.minusDays(29), today), apps.installed,
        combine(usage.firstRecordedAt, locks.past, locks.summary, ::Triple),
    ) { options, access, days, installed, (first, past, focus) ->
        val since = first?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        StatsState(
            options, access, days.takeLast(7), installed.associateBy { it.packageName }, since,
            days, WeekReview.of(days.recordedSince(since), past, today), past, focus,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsState())

    fun app(packageName: String) = usage.days(today.minusDays(29), today, only = packageName)

    fun refresh() = viewModelScope.launch {
        allowed.value = usage.isAllowed()
        usage.refresh()
    }
}

@AndroidEntryPoint
class StatsActivity : ComponentActivity() {
    private val viewModel: StatsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val startPage = intent.getIntExtra(PAGE, 0)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            LifecycleResumeEffect(Unit) {
                viewModel.refresh()
                onPauseOrDispose { }
            }
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = state.settings.lightTheme
                isAppearanceLightNavigationBars = state.settings.lightTheme
            }
            CompositionLocalProvider(LocalAppArt provides viewModel.art) {
                OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme, state.settings.softTiles, TileStyle.named(state.settings.tileStyle)) { StatsScreen(state, startPage, viewModel::app) }
            }
        }
    }

    companion object {
        private const val PAGE = "page"
        fun weekIntent(context: Context): Intent = pageIntent(context, 1)
        fun lockIntent(context: Context): Intent = pageIntent(context, 3)

        private fun pageIntent(context: Context, page: Int): Intent =
            Intent(context, StatsActivity::class.java).putExtra(PAGE, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

@Composable
private fun StatsScreen(state: StatsState, startPage: Int, history: (String) -> Flow<List<DayUsage>>) {
    val context = LocalContext.current
    var app by rememberSaveable { mutableStateOf<String?>(null) }
    val onApp = { name: String -> app = name }
    BackHandler(enabled = app != null) { app = null }
    Column(Modifier.fillMaxSize().background(Og.colors.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Og.wp(24), top = Og.wp(12), end = Og.wp(24)), Arrangement.SpaceBetween) {
            BasicText(stringResource(R.string.stats_header), style = Og.text(20f, FontWeight.SemiBold))
            if (state.allowed) {
                BasicText(
                    stringResource(R.string.share),
                    Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { context.startActivity(Intent(context, ShareActivity::class.java)) },
                    style = Og.text(20f, FontWeight.SemiBold, Og.colors.accent),
                )
            }
        }
        if (!state.allowed) return@Column Permission()
        app?.let { name ->
            val days by remember(name) { history(name) }.collectAsStateWithLifecycle(emptyList())
            return@Column AppPage(name, state, days)
        }
        val pager = rememberPagerState(startPage) { 4 }
        val scope = rememberCoroutineScope()
        val names = rememberScrollState()
        LaunchedEffect(pager.currentPage) { names.animateScrollTo(names.maxValue * pager.currentPage / 3) }
        Row(Modifier.horizontalScroll(names).padding(horizontal = Og.wp(22)), Arrangement.spacedBy(Og.wp(22))) {
            listOf(R.string.today, R.string.week, R.string.month, R.string.lock_page).forEachIndexed { page, name ->
                BasicText(
                    stringResource(name),
                    Modifier.clickable(remember { MutableInteractionSource() }, null) { scope.launch { pager.animateScrollToPage(page) } },
                    style = Og.text(54f, FontWeight.Light, if (pager.currentPage == page) Og.colors.foreground else Og.colors.disabledText),
                )
            }
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> Today(state, onApp)
                1 -> Week(state, onApp)
                2 -> Month(state, onApp)
                else -> LockStats(state)
            }
        }
    }
}

@Composable
private fun Permission() {
    val context = LocalContext.current
    Column(Modifier.padding(Og.wp(24))) {
        BasicText(stringResource(R.string.usage_title), style = Og.text(44f, FontWeight.Light))
        BasicText(stringResource(R.string.usage_help), Modifier.padding(vertical = Og.wp(18)), style = Og.text(23f, color = Og.colors.subtle))
        Box(
            Modifier.tilt().border(Og.wp(2.5f), Og.colors.foreground, Og.shape)
                .clickable(remember { MutableInteractionSource() }, null) {
                    // Some phones have no page for a single app, only the full list.
                    val page = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    runCatching { context.startActivity(Intent(page).setData(Uri.fromParts("package", context.packageName, null))) }
                        .onFailure { context.startActivity(page) }
                }.padding(Og.wp(18), Og.wp(9)),
        ) { BasicText(stringResource(R.string.usage_allow), style = Og.text(22f, FontWeight.SemiBold)) }
    }
}

@Composable
private fun Today(state: StatsState, onApp: (String) -> Unit) {
    val day = state.days.lastOrNull() ?: return
    val most = day.apps.firstOrNull()?.millis ?: 0
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Og.wp(24), Og.wp(6), Og.wp(24), 64.dp)) {
        item {
            BasicText(UsageSummary.duration(day.millis), style = Og.text(88f, FontWeight.Light, Og.colors.accent))
            BasicText(pluralStringResource(R.plurals.unlocks_today, day.unlocks, day.unlocks), style = Og.text(23f, color = Og.colors.subtle))
            Bars(
                day.hours, Modifier.padding(top = Og.wp(18)).fillMaxWidth().height(Og.wp(120)),
                stringResource(R.string.hours_chart, UsageSummary.duration(day.millis)),
            )
            Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(20)), Arrangement.SpaceBetween) {
                listOf("0", "6", "12", "18", "24").forEach { BasicText(it, style = Og.text(16f, color = Og.colors.subtle)) }
            }
        }
        item {
            Facts(
                (day.apps.maxOfOrNull { it.longest } ?: 0).let(UsageSummary::duration) to R.string.fact_longest,
                day.apps.sumOf { it.opens }.toString() to R.string.fact_opens,
                day.apps.size.toString() to R.string.fact_apps,
            )
        }
        items(day.apps, key = { it.packageName }) { AppLine(it, state.apps[it.packageName], most, onApp) }
    }
}

@Composable
private fun Week(state: StatsState, onApp: (String) -> Unit) {
    // Days before recording began are unknown, not zero, so they stay out of the average.
    val known = state.days.recordedSince(state.recordingSince)
    val period = PeriodUsage.of(known, LocalDate.now())
    val average = period.average
    val totals = period.apps
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Og.wp(24), Og.wp(6), Og.wp(24), 64.dp)) {
        item {
            BasicText(UsageSummary.duration(average), style = Og.text(88f, FontWeight.Light, Og.colors.accent))
            BasicText(pluralStringResource(R.plurals.average_over, period.days, period.days), style = Og.text(23f, color = Og.colors.subtle))
            Bars(
                state.days.map { it.millis }, Modifier.padding(top = Og.wp(18)).fillMaxWidth().height(Og.wp(150)),
                stringResource(R.string.week_chart, UsageSummary.duration(average)),
            )
            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(20))) {
                state.days.forEach {
                    BasicText(
                        it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), Modifier.weight(1f),
                        style = Og.text(16f, color = Og.colors.subtle).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1,
                    )
                }
            }
        }
        item {
            WeeklyAlerts(state)
            Kinds(totals)
        }
        items(totals, key = { it.packageName }) { AppLine(it, state.apps[it.packageName], totals.first().millis, onApp) }
    }
}

@Composable
fun Bars(values: List<Long>, modifier: Modifier, description: String) {
    val top = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Row(modifier.clearAndSetSemantics { contentDescription = description }, Arrangement.spacedBy(Og.wp(if (values.size > 10) 4 else 12)), Alignment.Bottom) {
        values.forEach { value ->
            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.BottomCenter) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight((value.toFloat() / top).coerceAtLeast(0.015f))
                        .background(if (value > 0) Og.colors.accent else Og.colors.disabledTile),
                )
            }
        }
    }
}

@Composable
fun AppLine(usage: AppUsage, app: AppRow?, most: Long, onApp: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onApp(usage.packageName) }.padding(bottom = Og.wp(14)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = app?.let { rememberAppArt(it) }
        OnBlock { Box(Modifier.size(Og.wp(52)).block(art?.block)) { AppSymbol(art, Og.wp(32)) } }
        Column(Modifier.padding(start = Og.wp(16)).weight(1f)) {
            Row {
                BasicText(app?.label ?: usage.packageName, Modifier.weight(1f), style = Og.text(24f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(UsageSummary.duration(usage.millis), Modifier.padding(start = Og.wp(8)), style = Og.text(24f))
            }
            Box(Modifier.padding(vertical = Og.wp(4)).fillMaxWidth(if (most > 0) (usage.millis.toFloat() / most).coerceIn(0.01f, 1f) else 0.01f).height(Og.wp(5)).background(Og.colors.accent))
            BasicText(
                stringResource(R.string.opens_and_longest, pluralStringResource(R.plurals.opens, usage.opens, usage.opens), UsageSummary.duration(usage.longest)),
                style = Og.text(17f, color = Og.colors.subtle),
            )
        }
    }
}
