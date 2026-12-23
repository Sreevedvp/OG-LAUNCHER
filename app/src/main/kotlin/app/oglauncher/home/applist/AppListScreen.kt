package app.oglauncher.home.applist

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.Turnstile
import app.oglauncher.core.design.tilt
import app.oglauncher.core.design.turnstile
import app.oglauncher.core.domain.apps.AppIndex
import app.oglauncher.home.LauncherState
import app.oglauncher.home.R
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt
import app.oglauncher.home.start.CircleButton
import kotlinx.coroutines.launch

/** App list sizes in Windows Phone units, measured from a Lumia running 8.1. */
private object Metrics {
    const val ICON_LEFT = 86f
    const val ICON = 52f
    const val GAP = 12f
    const val TEXT_LEFT = 17f
    const val NAME = 32f
    const val LETTER = 34f
    const val SEARCH_LEFT = 25f
}

private sealed interface Entry {
    data class Header(val letter: Char) : Entry
    data class App(val row: AppRow) : Entry
}

@Composable
fun AppListScreen(
    state: LauncherState,
    list: LazyListState,
    turnstile: Turnstile,
    isShown: Boolean,
    onOpen: (AppRow) -> Unit,
    onPin: (AppRow) -> Unit,
    onUninstall: (AppRow) -> Unit,
    onInfo: (AppRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var jumping by rememberSaveable { mutableStateOf(false) }
    var menuFor by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(isShown) {
        if (!isShown) {
            query = null
            jumping = false
            menuFor = null
        }
    }
    BackHandler(enabled = isShown && (query != null || jumping || menuFor != null)) {
        when {
            jumping -> jumping = false
            menuFor != null -> menuFor = null
            else -> query = null
        }
    }

    val entries = remember(state.groups) {
        state.groups.flatMap { group -> listOf(Entry.Header(group.letter)) + group.items.map(Entry::App) }
    }
    val found = remember(state.apps, query) { query?.takeIf { it.isNotBlank() }?.let { AppIndex.search(state.apps, it) { app -> app.label } } }
    val shown = found?.map(Entry::App) ?: entries

    Box(modifier.fillMaxSize().background(Og.colors.background)) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(Modifier.fillMaxSize().imePadding()) {
            if (query != null) {
                SearchBox({ if (query != null) query = it }, onGo = { found?.firstOrNull()?.let(onOpen) }, Modifier.statusBarsPadding())
            }
            Box(Modifier.weight(1f)) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    if (query == null) list else remember(query) { LazyListState() },
                    PaddingValues(top = if (query == null) top + Og.wp(12) else Og.wp(12), bottom = bottom + Og.wp(48)),
                ) {
                    items(
                        shown,
                        key = { if (it is Entry.App) it.row.key else (it as Entry.Header).letter.toString() },
                        contentType = { it is Entry.App },
                    ) { entry ->
                        when (entry) {
                            is Entry.Header -> LetterHeader(entry.letter, turnstile, list) { jumping = true }
                            is Entry.App -> AppRowItem(
                                app = entry.row,
                                pinned = entry.row.key in state.pinned,
                                menuOpen = menuFor == entry.row.key,
                                turnstile = turnstile,
                                list = list,
                                onOpen = { if (menuFor != null) menuFor = null else onOpen(entry.row) },
                                onMenu = { menuFor = entry.row.key },
                                onPin = { menuFor = null; onPin(entry.row) },
                                onUninstall = { menuFor = null; onUninstall(entry.row) },
                                onInfo = { menuFor = null; onInfo(entry.row) },
                            )
                        }
                    }
                }
                if (found?.isEmpty() == true) {
                    BasicText(
                        stringResource(R.string.nothing_found),
                        Modifier.padding(Og.wp(Metrics.SEARCH_LEFT), Og.wp(24)),
                        style = Og.text(27f, color = Og.colors.subtle),
                    )
                }
            }
        }
        if (query == null) {
            CircleButton(
                DesignR.drawable.ic_og_search,
                stringResource(R.string.search),
                { menuFor = null; query = "" },
                Modifier.padding(start = Og.wp(Metrics.SEARCH_LEFT), top = top + Og.wp(17)),
                mirrored = true,
            )
        }
        JumpList(
            visible = jumping,
            available = remember(state.groups) { state.groups.mapTo(HashSet()) { it.letter } },
            onPick = { letter ->
                jumping = false
                val index = entries.indexOfFirst { it is Entry.Header && it.letter == letter }
                if (index >= 0) scope.launch { list.scrollToItem(index) }
            },
            onDismiss = { jumping = false },
        )
    }
}

@Composable
private fun LetterHeader(letter: Char, turnstile: Turnstile, list: LazyListState, onClick: () -> Unit) {
    val description = stringResource(R.string.jump_from, letter.toString())
    val left = with(LocalDensity.current) { Og.wp(Metrics.ICON_LEFT).toPx() }
    Box(
        Modifier
            .padding(start = Og.wp(Metrics.ICON_LEFT), bottom = Og.wp(Metrics.GAP))
            .turnstile(turnstile, letter, { list.rankOf(letter.toString()) }, left)
            .tilt()
            .size(Og.wp(Metrics.ICON))
            .border(Og.wp(2.5f), Og.colors.accent)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        BasicText(
            letter.toString(),
            Modifier.align(Alignment.BottomStart).padding(start = Og.wp(9), bottom = Og.wp(6)),
            style = Og.text(Metrics.LETTER, color = Og.colors.accent),
        )
    }
}

@Composable
private fun AppRowItem(
    app: AppRow,
    pinned: Boolean,
    menuOpen: Boolean,
    turnstile: Turnstile,
    list: LazyListState,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onPin: () -> Unit,
    onUninstall: () -> Unit,
    onInfo: () -> Unit,
) {
    val art = rememberAppArt(app)
    Column(Modifier.fillMaxWidth().turnstile(turnstile, app.key, { list.rankOf(app.key) }, 0f)) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    remember { MutableInteractionSource() }, null,
                    onLongClickLabel = stringResource(R.string.more_options),
                    onLongClick = onMenu,
                    onClick = onOpen,
                )
                .tilt()
                .padding(start = Og.wp(Metrics.ICON_LEFT), bottom = Og.wp(Metrics.GAP)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(Og.wp(Metrics.ICON)).background(art?.color ?: Og.colors.accent).clipToBounds()) {
                AppSymbol(art, Og.wp(Metrics.ICON * 0.62f))
            }
            BasicText(
                app.label,
                Modifier.padding(start = Og.wp(Metrics.TEXT_LEFT)),
                style = Og.text(Metrics.NAME),
                maxLines = 1,
                softWrap = false,
            )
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
    BasicTextField(
        state = field,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Og.wp(13), vertical = Og.wp(12))
            .border(Og.wp(2.5f), Og.colors.accent)
            .background(Color.White)
            .padding(Og.wp(12), Og.wp(9))
            .focusRequester(focus)
            .semantics { contentDescription = hint },
        textStyle = Og.text(25f, color = Color.Black),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(Og.colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        onKeyboardAction = { onGo() },
        decorator = { content ->
            Box {
                if (field.text.isEmpty()) BasicText(hint, style = Og.text(25f, color = Color(0xFF777777)))
                content()
            }
        },
    )
}

/** Row on screen, used to order the turnstile. */
private fun LazyListState.rankOf(key: String): Int =
    layoutInfo.visibleItemsInfo.indexOfFirst { it.key == key }
