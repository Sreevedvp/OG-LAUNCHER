package app.oglauncher.home.applist

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.Turnstile
import app.oglauncher.core.design.OnBlock
import app.oglauncher.core.design.block
import app.oglauncher.core.design.tilt
import app.oglauncher.core.design.turnstile
import app.oglauncher.core.domain.apps.AppIndex
import app.oglauncher.home.LauncherState
import app.oglauncher.home.R
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt
import app.oglauncher.home.hub.belowCamera
import app.oglauncher.home.start.CircleButton
import kotlinx.coroutines.launch

/** App list sizes in Windows Phone units. */
private object Metrics {
    /** Room for the group letter, left of the icons. */
    const val GUTTER = 52f
    const val ICON = 52f
    const val GAP = 12f
    const val TEXT_LEFT = 17f
    const val NAME = 33f
    const val LETTER = 24f
    const val EDGE = 24f
}

/** How much of the page stays empty above the list. */
private const val REACH = 0.09f

/** [leads] is set on the first app of each letter. */
private class Entry(val app: AppRow, val letter: Char, val leads: Boolean)

@Composable
fun AppListScreen(
    state: LauncherState,
    list: LazyListState,
    turnstile: Turnstile,
    isShown: Boolean,
    query: String?,
    onQuery: (String?) -> Unit,
    onOpen: (AppRow) -> Unit,
    onPin: (AppRow) -> Unit,
    onUninstall: (AppRow) -> Unit,
    onInfo: (AppRow) -> Unit,
    onLimit: (AppRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var jumping by rememberSaveable { mutableStateOf(false) }
    var menuFor by rememberSaveable { mutableStateOf<String?>(null) }
    var scrubbed by remember { mutableStateOf<Char?>(null) }

    LaunchedEffect(isShown) {
        if (!isShown) {
            onQuery(null)
            jumping = false
            menuFor = null
        }
    }
    BackHandler(enabled = isShown && (query != null || jumping || menuFor != null)) {
        when {
            jumping -> jumping = false
            menuFor != null -> menuFor = null
            else -> onQuery(null)
        }
    }

    val entries = remember(state.groups) {
        state.groups.flatMap { group -> group.items.mapIndexed { index, app -> Entry(app, group.letter, leads = index == 0) } }
    }
    val found = remember(state.apps, query) {
        query?.takeIf { it.isNotBlank() }?.let { text ->
            AppIndex.search(state.apps, text) { it.label }.map { Entry(it, ' ', leads = false) }
        }
    }

    Box(modifier.fillMaxSize().background(Og.colors.background)) {
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(Modifier.fillMaxSize().belowCamera().imePadding()) {
            if (query != null) {
                SearchBox({ onQuery(it) }, onGo = { found?.firstOrNull()?.let { onOpen(it.app) } }, Modifier)
            } else {
                Title(state.apps.size)
                // The list starts lower on the page, within reach of a thumb, and so does the search button.
                Spacer(Modifier.fillMaxHeight(REACH))
                Row(Modifier.fillMaxWidth().padding(end = Og.wp(13), bottom = Og.wp(8)), Arrangement.End) {
                    CircleButton(DesignR.drawable.ic_og_search, stringResource(R.string.search), { menuFor = null; onQuery("") })
                }
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                val density = LocalDensity.current
                val viewport = constraints.maxHeight
                val pitch = with(density) { Og.wp(Metrics.ICON + Metrics.GAP).toPx() }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    if (query == null) list else remember(query) { LazyListState() },
                    PaddingValues(top = Og.wp(6), bottom = bottom + Og.wp(48)),
                ) {
                    items(found ?: entries, key = { it.app.key }) { entry ->
                        AppRowItem(
                            entry = entry,
                            pinned = entry.app.key in state.pinned,
                            menuOpen = menuFor == entry.app.key,
                            // While a finger is on the rail, only that letter stays lit.
                            dimmed = { scrubbed.let { it != null && it != entry.letter } },
                            turnstile = turnstile,
                            list = list,
                            onLetter = { jumping = true },
                            onOpen = { if (menuFor != null) menuFor = null else onOpen(entry.app) },
                            onMenu = { menuFor = entry.app.key },
                            onPin = { menuFor = null; onPin(entry.app) },
                            onUninstall = { menuFor = null; onUninstall(entry.app) },
                            onInfo = { menuFor = null; onInfo(entry.app) },
                            onLimit = { menuFor = null; onLimit(entry.app) },
                        )
                    }
                }
                if (found?.isEmpty() == true) {
                    BasicText(
                        stringResource(R.string.nothing_found),
                        Modifier.padding(Og.wp(Metrics.EDGE)),
                        style = Og.text(27f, color = Og.colors.subtle),
                    )
                }
                if (query == null) {
                    val room = maxHeight - bottom - Og.wp(24)
                    val letters = remember(state.groups) { state.groups.map { it.letter } }
                    val railTop = with(density) { ((maxHeight - bottom - minOf(room, Og.wp(34) * letters.size)) / 2).toPx() }
                    LetterRail(
                        letters, room,
                        onLetter = { letter, y ->
                            scrubbed = letter
                            if (letter != null) {
                                menuFor = null
                                val index = entries.indexOfFirst { it.letter == letter }
                                val height = entries.count { it.letter == letter } * pitch
                                // Bring the apps to the finger, but keep the whole group in view.
                                val at = (railTop + y - pitch / 2).coerceIn(0f, (viewport - height).coerceAtLeast(0f))
                                scope.launch { list.scrollToItem(index, -at.toInt()) }
                            }
                        },
                        onOpenGrid = { jumping = true },
                        Modifier.align(Alignment.TopEnd).padding(top = with(density) { railTop.toDp() }),
                    )
                }
            }
        }
        JumpList(
            visible = jumping,
            available = remember(state.groups) { state.groups.mapTo(HashSet()) { it.letter } },
            onPick = { letter ->
                jumping = false
                val index = entries.indexOfFirst { it.letter == letter }
                if (index >= 0) scope.launch { list.scrollToItem(index) }
            },
            onDismiss = { jumping = false },
        )
    }
}

@Composable
private fun Title(count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = Og.wp(Metrics.EDGE), end = Og.wp(13), top = Og.wp(4), bottom = Og.wp(8)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(stringResource(R.string.apps_title), Modifier.alignByBaseline(), style = Og.text(92f, FontWeight.Light))
        BasicText(
            count.toString(), Modifier.alignByBaseline().padding(start = Og.wp(10)).weight(1f),
            style = Og.text(26f, color = Og.colors.subtle),
        )
    }
}

@Composable
private fun AppRowItem(
    entry: Entry,
    pinned: Boolean,
    menuOpen: Boolean,
    dimmed: () -> Boolean,
    turnstile: Turnstile,
    list: LazyListState,
    onLetter: () -> Unit,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onPin: () -> Unit,
    onUninstall: () -> Unit,
    onInfo: () -> Unit,
    onLimit: () -> Unit,
) {
    val app = entry.app
    val art = rememberAppArt(app)
    Column(
        Modifier
            .fillMaxWidth()
            .turnstile(turnstile, app.key, { list.rankOf(app.key) }, 0f)
            .graphicsLayer { alpha = if (dimmed()) 0.18f else 1f },
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(Metrics.GAP)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(Og.wp(Metrics.GUTTER)).height(Og.wp(Metrics.ICON)), Alignment.Center) {
                if (entry.leads) {
                    val description = stringResource(R.string.jump_from, entry.letter.toString())
                    Box(
                        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onLetter)
                            .semantics { contentDescription = description },
                        Alignment.Center,
                    ) {
                        BasicText(entry.letter.toString(), style = Og.text(Metrics.LETTER, FontWeight.SemiBold, Og.colors.symbol(null)))
                    }
                }
            }
            Row(
                Modifier
                    .weight(1f)
                    .combinedClickable(
                        remember { MutableInteractionSource() }, null,
                        onLongClickLabel = stringResource(R.string.more_options),
                        onLongClick = onMenu,
                        onClick = onOpen,
                    )
                    .tilt()
                    .padding(end = Og.wp(50)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnBlock { Box(Modifier.size(Og.wp(Metrics.ICON)).block(art?.block)) { AppSymbol(art, Og.wp(Metrics.ICON * 0.62f)) } }
                BasicText(
                    app.label,
                    Modifier.padding(start = Og.wp(Metrics.TEXT_LEFT)),
                    style = Og.text(Metrics.NAME),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val grow = tween<androidx.compose.ui.unit.IntSize>(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)
        AnimatedVisibility(menuOpen, enter = expandVertically(grow), exit = shrinkVertically(grow)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Og.wp(13), end = Og.wp(13), bottom = Og.wp(Metrics.GAP))
                    .background(Og.colors.foreground)
                    .padding(vertical = Og.wp(12)),
            ) {
                if (!pinned) MenuItem(stringResource(R.string.pin), onPin)
                if (!app.isSystem) MenuItem(stringResource(R.string.uninstall), onUninstall)
                MenuItem(stringResource(R.string.set_limit), onLimit)
                MenuItem(stringResource(R.string.app_info), onInfo)
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    BasicText(
        text,
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .tilt()
            .padding(horizontal = Og.wp(24), vertical = Og.wp(12)),
        style = Og.text(27f, color = Og.colors.background),
    )
}

@Composable
private fun SearchBox(onChange: (String) -> Unit, onGo: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val field = rememberTextFieldState()
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect(onChange) }
    val hint = stringResource(R.string.search_hint)
    val accent = Og.colors.accent
    val line = Og.wp(3)
    BasicTextField(
        state = field,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Og.wp(24), end = Og.wp(24), top = Og.wp(22), bottom = Og.wp(18))
            .drawBehind { drawRect(accent, Offset(0f, size.height - line.toPx()), Size(size.width, line.toPx())) }
            .padding(top = Og.wp(8), bottom = Og.wp(12))
            .focusRequester(focus)
            .semantics { contentDescription = hint },
        textStyle = Og.text(42f, FontWeight.Light),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(Og.colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        onKeyboardAction = { onGo() },
        decorator = { content ->
            Box {
                if (field.text.isEmpty()) BasicText(hint, style = Og.text(42f, FontWeight.Light, Og.colors.subtle))
                content()
            }
        },
    )
}

/** Row on screen, used to order the turnstile. */
private fun LazyListState.rankOf(key: String): Int =
    layoutInfo.visibleItemsInfo.indexOfFirst { it.key == key }
