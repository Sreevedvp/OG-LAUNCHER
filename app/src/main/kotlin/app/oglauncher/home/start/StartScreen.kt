package app.oglauncher.home.start

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.round
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.zIndex
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.BlockColors
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OnBlock
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.Turnstile
import app.oglauncher.core.design.block
import app.oglauncher.core.design.tilt
import app.oglauncher.core.design.turnstile
import app.oglauncher.core.domain.tiles.TileOrder
import app.oglauncher.core.domain.tiles.TilePacker
import app.oglauncher.core.domain.tiles.TilePosition
import app.oglauncher.core.domain.tiles.TileSize
import app.oglauncher.home.LauncherState
import app.oglauncher.home.R
import app.oglauncher.home.StartTile
import app.oglauncher.home.art.AppArt
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt
import app.oglauncher.home.hub.belowCamera
import app.oglauncher.home.live.LiveContent
import app.oglauncher.home.live.HeroPager
import app.oglauncher.home.live.SlidingFaces
import app.oglauncher.home.live.TileBack
import app.oglauncher.home.live.TileBackFace
import app.oglauncher.home.widget.WidgetFace
import app.oglauncher.home.widget.Widgets
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tile grid sizes in Windows Phone units, measured from real 768 x 1280 screenshots. */
private class GridMetrics(val columns: Int) {
    val margin = if (columns == 6) 13f else 24f
    val gap = 12f
    val cell = (480f - 2 * margin - (columns - 1) * gap) / columns
    val label = if (columns == 6) 17f else 20f
    val inset = if (columns == 6) 9f else 11f

    fun span(cells: Int) = cells * cell + (cells - 1) * gap
    fun offset(cells: Int) = cells * (cell + gap)
}

@Composable
fun StartScreen(
    state: LauncherState,
    live: LiveContent,
    /** Start is in view and nothing covers it. Live tiles rest otherwise. */
    active: Boolean,
    /** Someone touched the phone recently and it is not saving power. Tiles hold still otherwise. */
    awake: Boolean,
    scroll: ScrollState,
    editing: String?,
    onEdit: (String?) -> Unit,
    turnstile: Turnstile,
    onOpen: (AppRow) -> Unit,
    onUnpin: (AppRow) -> Unit,
    onResize: (StartTile) -> Unit,
    onReorder: (List<String>) -> Unit,
    widgets: Widgets,
    /** The big tile now shows lock time, or screen time. */
    onHeroFace: (isLock: Boolean) -> Unit,
    /** Asks which folder a tile should go into. */
    onFolder: (StartTile) -> Unit,
    modifier: Modifier = Modifier,
    /** Comes after the last tile. */
    footer: @Composable () -> Unit,
) {
    val metrics = remember(state.columns) { GridMetrics(state.columns) }
    BackHandler(enabled = editing != null) { onEdit(null) }

    // While a tile is dragged the new order lives here; it is saved when the finger lifts.
    var draft by remember { mutableStateOf<List<String>?>(null) }
    val saved = state.tiles.map { it.app.key }
    LaunchedEffect(saved) { draft = null }
    val order = draft ?: saved
    val byKey = remember(state.tiles) { state.tiles.associateBy { it.app.key } }
    val tiles = order.mapNotNull(byKey::get)
    val positions = remember(tiles, state.columns) { TilePacker.pack(tiles.map { it.size }, state.columns) }
    val rows = TilePacker.rowCount(tiles.map { it.size }, positions, state.columns)
    val byPackage = remember(state.apps) { state.apps.associateBy { it.packageName } }

    val turned = rememberTurnedTiles(tiles, live, awake && active && editing == null)
    val density = LocalDensity.current
    val stepPx = with(density) { Og.wp(metrics.offset(1)).toPx() }
    val scope = rememberCoroutineScope()
    var viewport by remember { mutableIntStateOf(0) }

    Column(
        modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it.height }
            .clickable(remember { MutableInteractionSource() }, null, enabled = editing != null) { onEdit(null) }
            .verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.belowCamera())
        Spacer(Modifier.height(Og.wp(12)))
        Box(
            Modifier
                .size(Og.wp(480), if (rows == 0) Og.wp(0) else Og.wp(metrics.span(rows)))
                .padding(horizontal = Og.wp(metrics.margin)),
        ) {
            tiles.forEachIndexed { index, tile ->
                key(tile.app.key) {
                    val position = positions[index]
                    val currentOrder by rememberUpdatedState(order)
                    val currentLayout by rememberUpdatedState(tiles.zip(positions))
                    Tile(
                        tile = tile,
                        position = position,
                        metrics = metrics,
                        hero = { HeroPager(live, moving = awake && active && editing == null, byPackage::get, onHeroFace) },
                        editing = editing,
                        turnstile = turnstile,
                        firstVisibleRow = { (scroll.value / stepPx).toInt() },
                        back = live.backFor(tile.app)?.takeIf { tile.size == TileSize.MEDIUM || tile.size == TileSize.WIDE },
                        count = if (tile.isFolder) tile.inside.distinctBy { it.packageName }.sumOf { live.counts[it.packageName] ?: 0 } else live.counts[tile.app.packageName] ?: 0,
                        isTurned = tile.app.key in turned,
                        moving = awake && active && editing == null,
                        running = active,
                        onClick = {
                            when (editing) {
                                null -> onOpen(tile.app)
                                tile.app.key -> onEdit(null)
                                else -> onEdit(tile.app.key)
                            }
                        },
                        onLongClick = { onEdit(tile.app.key) },
                        onDrag = { center ->
                            val column = (center.x / stepPx).toInt()
                            val row = (center.y / stepPx).toInt()
                            val target = currentLayout.firstOrNull { (other, at) ->
                                column in at.column until at.column + other.size.columnsIn(state.columns) && row in at.row until at.row + other.size.rowsIn(state.columns)
                            }?.first?.app?.key
                            if (target != null && target != tile.app.key) {
                                draft = TileOrder.move(currentOrder, tile.app.key, target)
                            } else if (target == null && row >= currentLayout.maxOf { (other, at) -> at.row + other.size.rowsIn(state.columns) }) {
                                draft = currentOrder - tile.app.key + tile.app.key
                            }
                            // Near the top or bottom edge, bring more tiles into view.
                            val onScreen = center.y - scroll.value
                            val push = when {
                                onScreen < viewport * 0.12f -> -stepPx * 0.12f
                                onScreen > viewport * 0.82f -> stepPx * 0.12f
                                else -> 0f
                            }
                            if (push != 0f) scope.launch { scroll.scrollBy(push) }
                        },
                        onDrop = { draft?.let(onReorder) },
                        onUnpin = {
                            onEdit(null)
                            onUnpin(tile.app)
                        },
                        onResize = { onResize(tile) },
                        onFolder = if (tile.isFolder || tile.widgetId != null) null else ({ onFolder(tile) }),
                        widgets = widgets,
                    )
                }
            }
        }
        Spacer(Modifier.height(Og.wp(28)))
        footer()
        Spacer(Modifier.navigationBarsPadding().height(Og.wp(14)))
    }
}

/** Turns one tile over at a time, at irregular moments, and lets it rest before its next turn. */
@Composable
private fun rememberTurnedTiles(tiles: List<StartTile>, live: LiveContent, running: Boolean): Set<String> {
    var turned by remember { mutableStateOf(emptySet<String>()) }
    val candidates by rememberUpdatedState(
        tiles.filter { (it.size == TileSize.MEDIUM || it.size == TileSize.WIDE) && live.backFor(it.app).let { back -> back != null && back !is TileBack.Music } }.map { it.app.key },
    )
    LaunchedEffect(running) {
        val resting = ArrayDeque<String>()
        while (running) {
            delay(Random.nextLong(7_000, 13_000))
            turned = turned intersect candidates.toSet()
            val next = candidates.filter { it !in resting }.randomOrNull() ?: candidates.randomOrNull() ?: continue
            turned = if (next in turned) turned - next else turned + next
            resting.addLast(next)
            while (resting.size > (candidates.size - 1).coerceIn(0, 2)) resting.removeFirst()
        }
    }
    return turned
}

@Composable
private fun Tile(
    tile: StartTile,
    position: TilePosition,
    metrics: GridMetrics,
    editing: String?,
    turnstile: Turnstile,
    firstVisibleRow: () -> Int,
    back: TileBack?,
    count: Int,
    isTurned: Boolean,
    moving: Boolean,
    running: Boolean,
    hero: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDrop: () -> Unit,
    onUnpin: () -> Unit,
    onResize: () -> Unit,
    onFolder: (() -> Unit)?,
    widgets: Widgets,
) {
    val art = rememberAppArt(tile.app)
    val blockColor = if (tile.size == TileSize.HERO) BlockColors.Indigo else if (tile.isFolder) BlockColors.Slate else art?.block
    val move = tween<Dp>(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)
    val x by animateDpAsState(Og.wp(metrics.offset(position.column)), move, label = "x")
    val y by animateDpAsState(Og.wp(metrics.offset(position.row)), move, label = "y")
    val width by animateDpAsState(Og.wp(metrics.span(tile.size.columnsIn(metrics.columns))), move, label = "width")
    val height by animateDpAsState(Og.wp(metrics.span(tile.size.rowsIn(metrics.columns))), move, label = "height")

    val selected = editing == tile.app.key
    val away = tween<Float>(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)
    val scale by animateFloatAsState(if (editing != null && !selected) 0.92f else 1f, away, label = "scale")
    val fade by animateFloatAsState(if (editing != null && !selected) 0.6f else 1f, away, label = "fade")
    val density = LocalDensity.current
    val left = with(density) { (Og.wp(metrics.margin) + x).toPx() }

    // Top left corner of the dragged tile, in grid pixels. Null when it sits in its place.
    var held by remember { mutableStateOf<Offset?>(null) }
    val longClick by rememberUpdatedState(onLongClick)
    val drag by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    val place by rememberUpdatedState(with(density) { Offset(x.toPx(), y.toPx()) })
    val editLabel = stringResource(R.string.edit_tile)

    Box(
        Modifier
            .zIndex(if (held != null) 2f else if (selected) 1f else 0f)
            .offset { (held ?: with(density) { Offset(x.toPx(), y.toPx()) }).round() }
            .size(width, height)
            .turnstile(turnstile, tile.app.key, { position.row - firstVisibleRow() }, left),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = if (held != null) 1.05f else scale
                    scaleY = if (held != null) 1.05f else scale
                    alpha = fade
                }
                .tilt(enabled = editing == null && tile.widgetId == null)
                .semantics(mergeDescendants = true) {
                    contentDescription = if (count > 0) "${tile.app.label}, $count" else tile.app.label
                    onLongClick(editLabel) { longClick(); true }
                }
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            longClick()
                            held = place
                        },
                        onDragEnd = {
                            held = null
                            drop()
                        },
                        onDragCancel = {
                            held = null
                            drop()
                        },
                    ) { change, amount ->
                        change.consume()
                        val next = (held ?: place) + amount
                        held = next
                        drag(next + Offset(size.width / 2f, size.height / 2f))
                    }
                },
        ) {
            val widget = tile.widgetId
            if (widget != null) {
                WidgetFace(widget, widgets, editing != null, onLongClick)
                return@Box
            }
            val front: @Composable () -> Unit = {
                OnBlock { Box(Modifier.fillMaxSize().block(blockColor)) {
                    if (tile.size == TileSize.HERO) hero() else TileFace(tile, art, metrics, count)
                } }
            }
            val reverse: @Composable () -> Unit = {
                OnBlock { Box(Modifier.fillMaxSize().block(blockColor)) {
                    if (back != null) {
                        TileBackFace(back, metrics.label, metrics.inset, running)
                        if (back is TileBack.Photos) Name(tile, metrics, Color.White)
                    }
                } }
            }
            if (back is TileBack.Music) {
                SlidingFaces(moving, dots = false) { face -> if (face == 0) front() else reverse() }
            } else {
                TurningTile(isTurned && back != null, front, reverse)
            }
        }
        if (selected && held == null) EditBadges(tile.size, onUnpin, onResize, onFolder)
    }
}

/** Flips around its middle like a card. The faces swap when the tile is edge on. */
@Composable
private fun TurningTile(turned: Boolean, front: @Composable () -> Unit, back: @Composable () -> Unit) {
    val angle by animateFloatAsState(if (turned) 180f else 0f, tween(MotionSpec.FLIP_MS, easing = EaseOutCubic), label = "flip")
    val showBack by remember { derivedStateOf { angle > 90f } }
    Box(
        // 60 frames a second is plenty for a card turning; more would only cost battery.
        Modifier.preferredFrameRate(60f).fillMaxSize().graphicsLayer {
            rotationX = if (showBack) angle - 180f else angle
            cameraDistance = 14f
        },
    ) { if (showBack) back() else front() }
}

@Composable
private fun BoxScope.TileFace(tile: StartTile, art: AppArt?, metrics: GridMetrics, count: Int) {
    val small = tile.size == TileSize.SMALL
    if (tile.isFolder) {
        FolderFace(tile.inside, tile.size)
    } else if (tile.showsDate && !small) {
        DateFace(tile.size, metrics)
    } else {
        AppSymbol(art, Og.wp(metrics.span(tile.size.rowsIn(metrics.columns)) * if (small) 0.5f else 0.37f), fillsTile = tile.size != TileSize.WIDE)
    }
    if (count > 0) Count(count, small, metrics)
    if (!small && !(art is AppArt.Picture && tile.size == TileSize.MEDIUM)) Name(tile, metrics)
}

@Composable
private fun BoxScope.Name(tile: StartTile, metrics: GridMetrics, color: Color = Og.colors.onTile) = BasicText(
    tile.app.label,
    Modifier.align(Alignment.BottomStart).padding(start = Og.wp(metrics.inset), end = Og.wp(metrics.inset), bottom = Og.wp(metrics.inset * 0.9f)),
    style = Og.text(metrics.label, FontWeight.SemiBold, color),
    maxLines = 1,
    overflow = TextOverflow.Clip,
    softWrap = false,
)

/** A white pill in the corner. */
@Composable
private fun BoxScope.Count(count: Int, small: Boolean, metrics: GridMetrics) {
    val edge = Og.wp(if (small) 5f else metrics.inset)
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .padding(top = edge, end = edge)
            .defaultMinSize(minWidth = Og.wp(if (small) 21 else 27))
            .background(if (Og.colors.inBlock) Color.White else Og.colors.accent, CircleShape)
            .padding(horizontal = Og.wp(5)),
        Alignment.Center,
    ) {
        BasicText(if (count > 99) "99" else count.toString(), style = Og.text(if (small) 14f else 18f, FontWeight.Bold, if (Og.colors.inBlock) Color(0xFF1A1A1A) else Color.White))
    }
}

@Composable
private fun BoxScope.DateFace(size: TileSize, metrics: GridMetrics) {
    val today = rememberToday()
    Row(Modifier.align(Alignment.BottomEnd).padding(end = Og.wp(metrics.inset), bottom = Og.wp(metrics.inset * 0.2f))) {
        val large = if (size == TileSize.WIDE) 50f else 44f
        BasicText(
            today.weekday,
            Modifier.alignByBaseline().padding(end = Og.wp(6)),
            style = Og.text(metrics.label, FontWeight.SemiBold, Og.colors.onTile),
        )
        BasicText(today.day, Modifier.alignByBaseline(), style = Og.text(large, FontWeight.SemiBold, Og.colors.symbol(null)).copy(letterSpacing = (-0.05).em))
    }
}

@Composable
private fun BoxScope.EditBadges(size: TileSize, onUnpin: () -> Unit, onResize: () -> Unit, onFolder: (() -> Unit)?) {
    val out = Og.wp(15)
    Badge(DesignR.drawable.ic_og_pin_off, stringResource(R.string.unpin), onUnpin, Modifier.align(Alignment.TopEnd).offset(out, -out))
    if (onFolder != null) Badge(DesignR.drawable.ic_og_folder, stringResource(R.string.put_in_folder), onFolder, Modifier.align(Alignment.TopStart).offset(-out, -out))
    // Points the way the tile will change: medium shrinks, small grows wide, wide shrinks.
    val icon = if (size == TileSize.SMALL) DesignR.drawable.ic_og_arrow_maximize else DesignR.drawable.ic_og_arrow_minimize
    Badge(icon, stringResource(R.string.resize), onResize, Modifier.align(Alignment.BottomEnd).offset(out, out))
}

@Composable
private fun Badge(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .size(Og.wp(44))
            .background(Og.colors.foreground, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icon), null, Modifier.size(Og.wp(26)), colorFilter = ColorFilter.tint(Og.colors.background))
    }
}

/** The outlined round button used across Windows Phone. */
@Composable
fun CircleButton(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(Og.wp(42))
            .border(Og.wp(2.5f), Og.colors.foreground, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icon), null, Modifier.size(Og.wp(23)), colorFilter = ColorFilter.tint(Og.colors.foreground))
    }
}
