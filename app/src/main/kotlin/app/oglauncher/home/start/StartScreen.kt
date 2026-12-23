package app.oglauncher.home.start

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.Turnstile
import app.oglauncher.core.design.tilt
import app.oglauncher.core.design.turnstile
import app.oglauncher.core.domain.tiles.TileSize
import app.oglauncher.home.LauncherState
import app.oglauncher.home.R
import app.oglauncher.home.StartTile
import app.oglauncher.home.art.AppArt
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt

/** Tile grid sizes in Windows Phone units, measured from real 768 x 1280 screenshots. */
private class GridMetrics(columns: Int) {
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
    scroll: ScrollState,
    editing: String?,
    onEdit: (String?) -> Unit,
    turnstile: Turnstile,
    onOpen: (AppRow) -> Unit,
    onUnpin: (AppRow) -> Unit,
    onResize: (StartTile) -> Unit,
    onShowApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = remember(state.columns) { GridMetrics(state.columns) }

    BackHandler(enabled = editing != null) { onEdit(null) }

    Column(
        modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, null, enabled = editing != null) { onEdit(null) }
            .verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Spacer(Modifier.height(Og.wp(12)))
        Box(
            Modifier
                .size(Og.wp(480), if (state.rows == 0) Og.wp(0) else Og.wp(metrics.span(state.rows)))
                .padding(horizontal = Og.wp(metrics.margin)),
        ) {
            val firstRow = { (scroll.value / GRID_ROW_PX_GUESS).toInt() }
            state.tiles.forEach { tile ->
                key(tile.app.key) {
                    Tile(
                        tile = tile,
                        metrics = metrics,
                        editing = editing,
                        turnstile = turnstile,
                        firstVisibleRow = firstRow,
                        onClick = {
                            when (editing) {
                                null -> onOpen(tile.app)
                                tile.app.key -> onEdit(null)
                                else -> onEdit(tile.app.key)
                            }
                        },
                        onLongClick = { onEdit(tile.app.key) },
                        onUnpin = {
                            onEdit(null)
                            onUnpin(tile.app)
                        },
                        onResize = { onResize(tile) },
                    )
                }
            }
        }
        if (state.loaded) {
            Box(Modifier.fillMaxWidth().padding(Og.wp(13), Og.wp(18)), Alignment.CenterEnd) {
                val description = stringResource(R.string.all_apps)
                CircleButton(
                    DesignR.drawable.ic_og_arrow_right, description, onShowApps,
                    Modifier.turnstile(turnstile, "arrow", { state.rows }, with(LocalDensity.current) { Og.wp(425).toPx() }),
                )
            }
        }
        Spacer(Modifier.height(Og.wp(24)).navigationBarsPadding())
    }
}

/** Used only to order the turnstile, so a rough row height is enough. */
private const val GRID_ROW_PX_GUESS = 180f

@Composable
private fun Tile(
    tile: StartTile,
    metrics: GridMetrics,
    editing: String?,
    turnstile: Turnstile,
    firstVisibleRow: () -> Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUnpin: () -> Unit,
    onResize: () -> Unit,
) {
    val art = rememberAppArt(tile.app)
    val move = tween<Dp>(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)
    val x by animateDpAsState(Og.wp(metrics.offset(tile.position.column)), move, label = "x")
    val y by animateDpAsState(Og.wp(metrics.offset(tile.position.row)), move, label = "y")
    val width by animateDpAsState(Og.wp(metrics.span(tile.size.columns)), move, label = "width")
    val height by animateDpAsState(Og.wp(metrics.span(tile.size.rows)), move, label = "height")

    val selected = editing == tile.app.key
    val away = tween<Float>(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)
    val scale by animateFloatAsState(if (editing != null && !selected) 0.92f else 1f, away, label = "scale")
    val fade by animateFloatAsState(if (editing != null && !selected) 0.6f else 1f, away, label = "fade")
    val left = with(LocalDensity.current) { (Og.wp(metrics.margin) + x).toPx() }

    Box(
        Modifier
            .zIndex(if (selected) 1f else 0f)
            .offset(x, y)
            .size(width, height)
            .turnstile(turnstile, tile.app.key, { tile.position.row - firstVisibleRow() }, left),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = fade
                }
                .tilt(enabled = editing == null)
                .background(art?.color ?: Og.colors.accent)
                .clipToBounds()
                .semantics(mergeDescendants = true) { contentDescription = tile.app.label }
                .combinedClickable(
                    remember { MutableInteractionSource() }, null,
                    onLongClickLabel = stringResource(R.string.edit_tile),
                    onLongClick = onLongClick,
                    onClick = onClick,
                ),
        ) {
            TileFace(tile, art, metrics)
        }
        if (selected) EditBadges(tile.size, onUnpin, onResize)
    }
}

@Composable
private fun BoxScope.TileFace(tile: StartTile, art: AppArt?, metrics: GridMetrics) {
    val small = tile.size == TileSize.SMALL
    val dateFace = tile.showsDate && !small
    if (dateFace) {
        DateFace(tile.size, metrics)
    } else {
        AppSymbol(art, Og.wp(metrics.span(tile.size.rows) * if (small) 0.5f else 0.37f), fillsTile = tile.size != TileSize.WIDE)
    }
    val pictureHasOwnName = art is AppArt.Picture && tile.size == TileSize.MEDIUM
    if (!small && !pictureHasOwnName) {
        BasicText(
            tile.app.label,
            Modifier.align(Alignment.BottomStart).padding(start = Og.wp(metrics.inset), end = Og.wp(metrics.inset), bottom = Og.wp(metrics.inset * 0.9f)),
            style = Og.text(metrics.label, FontWeight.SemiBold, Color.White),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            softWrap = false,
        )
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
            style = Og.text(metrics.label, FontWeight.SemiBold, Color.White),
        )
        BasicText(today.day, Modifier.alignByBaseline(), style = Og.text(large, FontWeight.SemiBold, Color.White).copy(letterSpacing = (-0.05).em))
    }
}

@Composable
private fun BoxScope.EditBadges(size: TileSize, onUnpin: () -> Unit, onResize: () -> Unit) {
    val out = Og.wp(15)
    Badge(DesignR.drawable.ic_og_pin_off, stringResource(R.string.unpin), onUnpin, Modifier.align(Alignment.TopEnd).offset(out, -out))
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
fun CircleButton(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, mirrored: Boolean = false) {
    Box(
        modifier
            .size(Og.wp(42))
            .border(Og.wp(2.5f), Og.colors.foreground, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icon), null, Modifier.size(Og.wp(25)).graphicsLayer { scaleX = if (mirrored) -1f else 1f }, colorFilter = ColorFilter.tint(Og.colors.foreground))
    }
}
