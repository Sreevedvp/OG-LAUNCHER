package app.oglauncher.home.live

import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.BlockColors
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.block
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.home.R
import java.time.format.TextStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private const val EVERY_MS = 5_000L
private const val SLIDE_MS = 650

/** Enough pages to swipe either way without ever reaching an end, so the swipe never leaves this tile. */
private const val PAGES = 20_000

/**
 * Two faces of one tile, side by side. It slides to the other one every five seconds. A swipe on the tile does
 * the same, and moves only this tile.
 *
 * @param moving false while Start is resting or covered; then it stands still and costs nothing
 */
@Composable
fun SlidingFaces(moving: Boolean, onFace: (Int) -> Unit = {}, dots: Boolean = true, face: @Composable (Int) -> Unit) {
    val pager = rememberPagerState(PAGES / 2) { PAGES }
    LaunchedEffect(pager.currentPage) { onFace(pager.currentPage % 2) }
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Starts over after every change, so a page someone swiped to also stays for five seconds.
    LaunchedEffect(moving, pager.settledPage) {
        // Stopped halfway, by editing or leaving Start: come to rest on one face.
        if (!moving && pager.currentPageOffsetFraction != 0f) pager.animateScrollToPage(pager.currentPage)
        while (moving) {
            delay(EVERY_MS)
            if (held || pager.isScrollInProgress) continue
            try {
                pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(SLIDE_MS, easing = MotionSpec.EaseOut))
            } catch (_: CancellationException) {
                // A finger took over. Go on, unless we really are to stop.
                currentCoroutineContext().ensureActive()
            }
        }
    }
    Box(
        Modifier.fillMaxSize()
            // Our own swipe instead of the pager's: that one swallows a tap while the page slides by itself.
            .pointerInput(Unit) {
                var from = 0
                var moved = 0f
                fun settle() {
                    val far = size.width * 0.12f
                    val target = from + if (moved < -far) 1 else if (moved > far) -1 else 0
                    scope.launch { pager.animateScrollToPage(target, animationSpec = tween(MotionSpec.MOVE_MS, easing = MotionSpec.EaseOut)) }
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        from = pager.currentPage
                        moved = 0f
                        scope.launch { pager.stopScroll(MutatePriority.UserInput) }
                    },
                    onDragEnd = ::settle,
                    onDragCancel = ::settle,
                ) { change, amount ->
                    change.consume()
                    moved += amount
                    pager.dispatchRawDelta(-amount)
                }
            }
            .pointerInput(Unit) {
            // It does not start to slide under a finger, or holding it to edit would be a matter of luck.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                held = true
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                } finally {
                    held = false
                }
            }
        },
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = false) { page -> face(page % 2) }
        if (dots) Row(Modifier.align(Alignment.TopCenter).padding(top = Og.wp(10)), Arrangement.spacedBy(Og.wp(6))) {
            repeat(2) { dot -> Box(Modifier.size(Og.wp(6)).background(Og.colors.onTile.copy(alpha = if (pager.currentPage % 2 == dot) 0.9f else 0.35f), CircleShape)) }
        }
    }
}

/** The big tile: screen time and lock time, each on its own face. */
@Composable
fun HeroPager(live: LiveContent, moving: Boolean, appFor: (String) -> AppRow?, onFace: (isLock: Boolean) -> Unit) =
    SlidingFaces(moving, { onFace(it == 1) }) { face ->
        if (face == 0) {
            Box(Modifier.fillMaxSize().block(BlockColors.Indigo)) { TallyHero(live.tally, appFor) }
        } else {
            Box(Modifier.fillMaxSize().block(BlockColors.Emerald)) { LockHero(live.focus) }
        }
    }

/** Time spent in lock mode: today, the week, and what came of it. */
@Composable
private fun LockHero(focus: FocusTally) {
    val locale = LocalConfiguration.current.locales[0]
    val ink = Og.colors.symbol(null)
    Column(Modifier.fillMaxSize().padding(horizontal = Og.wp(18), vertical = Og.wp(14))) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Column {
                Text(stringResource(R.string.lock_hero), 17f, Og.colors.onTileSubtle, FontWeight.SemiBold)
                Text(duration(focus.today), 68f, ink, FontWeight.Light)
            }
            Column(Modifier.padding(top = Og.wp(2)), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.lock_hero_week, duration(focus.days.sumOf { it.second })), 17f, Og.colors.onTileSubtle)
                if (focus.isRunning) Text(stringResource(R.string.lock_hero_running), 17f, Og.colors.onTile)
            }
        }
        val most = focus.days.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = Og.wp(10)), Arrangement.spacedBy(Og.wp(14)), Alignment.Bottom) {
            focus.days.forEach { (day, minutes) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight((minutes.toFloat() / most).coerceAtLeast(0.03f)).background(
                                if (minutes == 0) Og.colors.onTile.copy(alpha = 0.12f) else ink.copy(alpha = if (day == focus.days.last().first) 1f else 0.55f),
                                RoundedCornerShape(topStart = Og.wp(3), topEnd = Og.wp(3)),
                            ),
                        )
                    }
                    Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), 14f, Og.colors.onTileSubtle)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Og.wp(10))) {
            listOf(
                focus.streak.toString() to R.string.day_streak,
                focus.done.toString() to R.string.locks_done,
                duration(focus.total) to R.string.focused_total,
            ).forEach { (value, label) ->
                Column(Modifier.weight(1f)) {
                    Text(value, 18f, Og.colors.onTile, FontWeight.SemiBold)
                    Text(stringResource(label), 15f, Og.colors.onTileSubtle)
                }
            }
        }
    }
}

private fun duration(minutes: Int) = UsageSummary.duration(minutes * 60_000L)

@Composable
private fun Text(text: String, size: Float, color: androidx.compose.ui.graphics.Color, weight: FontWeight = FontWeight.Normal) =
    BasicText(text, style = Og.text(size, weight, color), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
