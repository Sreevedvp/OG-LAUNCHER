package app.oglauncher.home.hub

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.MotionSpec
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt
import app.oglauncher.home.focus.FocusActivity
import app.oglauncher.home.live.Notice
import app.oglauncher.home.settings.SettingsActivity
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Calls [onReveal] when a finger moves up from the bottom edge. Only watches; scrolling still works. */
fun Modifier.revealFromBottom(enabled: Boolean, onReveal: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.y < size.height - 40.dp.toPx()) return@awaitEachGesture
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            if (down.position.y - change.position.y > 24.dp.toPx()) {
                onReveal()
                break
            }
        }
    }
}

// The three buttons at the foot of the hub. A locked phone has none.
/** Calls [onReveal] when a finger pulls down while [allowed]. Only watches, like the one above. */
fun Modifier.revealByPullingDown(enabled: Boolean, allowed: () -> Boolean, onReveal: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!allowed()) return@awaitEachGesture
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed || !allowed()) break
            val moved = change.position - down.position
            // A sideways or upward move is meant for something else.
            if (abs(moved.x) > 40.dp.toPx() || moved.y < -20.dp.toPx()) break
            if (moved.y > 70.dp.toPx()) {
                onReveal()
                break
            }
        }
    }
}

class HubButtons(val onBack: () -> Unit, val onStart: () -> Unit, val onSearch: () -> Unit)

/**
 * Status bar, quick switches, notifications and navigation in one sheet that rises from below.
 * It exists only while it is open, so it costs nothing the rest of the time.
 */
@Composable
fun BoxScope.Hub(
    open: Boolean,
    onClose: () -> Unit,
    notices: List<Notice>,
    connected: Boolean,
    appFor: (String) -> AppRow?,
    onDismiss: (Notice) -> Unit,
    onDismissAll: () -> Unit,
    buttons: HubButtons?,
) {
    Sheet(open, onClose) {
        Status(open)
        Switches(onClose)
        Notices(notices, connected, appFor, onDismiss, onDismissAll, onClose, Modifier.weight(1f, fill = false))
        Row(Modifier.fillMaxWidth().padding(top = Og.wp(6), bottom = 14.dp).height(54.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            HubButton(DesignR.drawable.ic_og_chevron_down, R.string.nav_hide, Og.colors.subtle, onClose)
            if (buttons != null) {
                HubButton(DesignR.drawable.ic_og_arrow_left, R.string.nav_back, Og.colors.foreground) { onClose(); buttons.onBack() }
                HubButton(DesignR.drawable.ic_og_mark, R.string.nav_start, Og.colors.symbol(null)) { onClose(); buttons.onStart() }
                HubButton(DesignR.drawable.ic_og_search, R.string.search, Og.colors.foreground) { onClose(); buttons.onSearch() }
            }
        }
    }
}

@Composable
private fun Status(open: Boolean) {
    val status = rememberPhoneStatus(open)
    Row(Modifier.fillMaxWidth().padding(horizontal = Og.wp(24), vertical = Og.wp(12)), Arrangement.SpaceBetween, Alignment.Bottom) {
        Column {
            BasicText(status.time, style = Og.text(54f, FontWeight.Light), maxLines = 1)
            BasicText(status.date, style = Og.text(19f, color = Og.colors.subtle), maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (status.battery >= 0) {
                BasicText("${status.battery}%", style = Og.text(26f, FontWeight.SemiBold, Og.colors.symbol(null)))
                if (status.charging) BasicText(stringResource(R.string.charging), style = Og.text(17f, color = Og.colors.subtle))
            }
            BasicText(
                stringResource(
                    when (status.link) {
                        Link.WIFI -> R.string.link_wifi
                        Link.MOBILE -> R.string.link_mobile
                        Link.OTHER -> R.string.link_other
                        Link.NONE -> R.string.link_none
                    },
                ),
                style = Og.text(17f, color = Og.colors.subtle),
            )
        }
    }
}

@Composable
private fun Switches(onClose: () -> Unit) {
    val context = LocalContext.current
    val torch = remember { Torch(context) }
    var lit by remember { mutableStateOf(false) }
    DisposableEffect(torch) {
        val stop = torch.watch { lit = it }
        onDispose { stop() }
    }
    // Android does not let apps switch these themselves, so each opens the system's own small panel.
    fun show(action: String) {
        runCatching { context.startActivity(Intent(action)) }.onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }
    fun go(target: Class<*>) {
        onClose()
        context.startActivity(Intent(context, target))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Og.wp(20), vertical = Og.wp(4)), Arrangement.spacedBy(Og.wp(8))) {
        Switch(DesignR.drawable.ic_og_wifi, R.string.link_wifi) { show(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }
        Switch(DesignR.drawable.ic_og_bluetooth, R.string.switch_bluetooth) { show(Settings.ACTION_BLUETOOTH_SETTINGS) }
        if (torch.exists) Switch(DesignR.drawable.ic_og_torch, R.string.switch_torch, lit) { torch.set(!lit) }
        Switch(DesignR.drawable.ic_og_volume, R.string.switch_volume) { show(Settings.Panel.ACTION_VOLUME) }
        Switch(DesignR.drawable.ic_og_focus, R.string.focus_label) { go(FocusActivity::class.java) }
        Switch(DesignR.drawable.ic_og_settings, R.string.settings_label) { go(SettingsActivity::class.java) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Switch(icon: Int, label: Int, on: Boolean? = null, onClick: () -> Unit) {
    val name = stringResource(label)
    val state = on?.let { stringResource(if (it) R.string.on else R.string.off) }
    Box(
        Modifier.weight(1f).tilt().clip(Og.shape).background(if (on == true) Og.colors.accent else Og.colors.tile)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = name
                state?.let { stateDescription = it }
            }
            .padding(vertical = Og.wp(17)),
        Alignment.Center,
    ) { Image(painterResource(icon), null, Modifier.size(Og.wp(28)), colorFilter = ColorFilter.tint(if (on == true) Color.White else Og.colors.symbol(null))) }
}

@Composable
private fun Notices(
    notices: List<Notice>,
    connected: Boolean,
    appFor: (String) -> AppRow?,
    onDismiss: (Notice) -> Unit,
    onDismissAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    Column(modifier.padding(horizontal = Og.wp(20))) {
        Row(Modifier.fillMaxWidth().padding(top = Og.wp(16), bottom = Og.wp(8)), Arrangement.SpaceBetween) {
            BasicText(stringResource(R.string.notifications), style = Og.text(20f, color = Og.colors.subtle))
            if (notices.any { it.canClear }) {
                BasicText(
                    stringResource(R.string.clear_all),
                    Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onDismissAll),
                    style = Og.text(20f, color = Og.colors.symbol(null)),
                )
            }
        }
        when {
            !connected -> Row(
                Modifier.fillMaxWidth().tilt().tileSurface().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }.padding(Og.wp(16)),
            ) { BasicText(stringResource(R.string.notification_help), style = Og.text(19f, color = Og.colors.onTile)) }
            notices.isEmpty() -> BasicText(stringResource(R.string.no_notifications), Modifier.padding(vertical = Og.wp(12)), style = Og.text(23f))
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Og.wp(8))) {
                items(notices, key = { it.key }) { notice ->
                    NoticeCard(
                        notice, appFor(notice.packageName),
                        onOpen = {
                            onClose()
                            notice.open?.let { send(context, it) }
                            if (notice.canClear) onDismiss(notice)
                        },
                        onDismiss = { onDismiss(notice) },
                        Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

/** Swipe either way to clear. */
@Composable
private fun NoticeCard(notice: Notice, app: AppRow?, onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val clear = stringResource(R.string.clear)
    Row(
        modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.toFloat() }
            .offset { IntOffset(slide.value.toInt(), 0) }
            .graphicsLayer { alpha = 1f - (abs(slide.value) / width).coerceIn(0f, 1f) }
            .tileSurface()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onOpen)
            .then(
                if (!notice.canClear) Modifier else Modifier.pointerInput(notice.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (abs(slide.value) > width * 0.3f) {
                                    slide.animateTo(if (slide.value > 0) width else -width, tween(160))
                                    onDismiss()
                                } else {
                                    slide.animateTo(0f, tween(160))
                                }
                            }
                        },
                    ) { change, amount ->
                        change.consume()
                        scope.launch { slide.snapTo(slide.value + amount) }
                    }
                }.semantics {
                    customActions = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction(clear) { onDismiss(); true })
                },
            )
            .padding(Og.wp(14)),
    ) {
        Box(Modifier.size(Og.wp(34))) { if (app != null) AppSymbol(rememberAppArt(app), Og.wp(28)) }
        Column(Modifier.padding(start = Og.wp(12)).weight(1f)) {
            Row(Modifier.fillMaxWidth()) {
                BasicText(notice.title.ifBlank { app?.label.orEmpty() }, Modifier.weight(1f), style = Og.text(20f, FontWeight.SemiBold, Og.colors.onTile), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(
                    age(notice.time),
                    Modifier.padding(start = Og.wp(8)), style = Og.text(15f, color = Og.colors.onTileSubtle), maxLines = 1,
                )
            }
            if (notice.text.isNotBlank()) BasicText(notice.text, style = Og.text(18f, color = Og.colors.onTileSubtle), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun age(time: Long): String {
    val now = System.currentTimeMillis()
    if (now - time < DateUtils.MINUTE_IN_MILLIS) return stringResource(R.string.just_now)
    return DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

private fun send(context: Context, intent: android.app.PendingIntent) {
    // Since Android 14 the sender has to say that it may open a screen.
    val options = ActivityOptions.makeBasic()
    if (Build.VERSION.SDK_INT >= 36) {
        options.pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
    } else if (Build.VERSION.SDK_INT >= 34) {
        @Suppress("DEPRECATION")
        options.pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
    }
    runCatching { intent.send(context, 0, null, null, null, null, options.toBundle()) }
}

@Composable
private fun HubButton(icon: Int, label: Int, tint: Color, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.size(56.dp).tilt().clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        Alignment.Center,
    ) { Image(painterResource(icon), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint)) }
}

/** A panel that rises from below. It exists only while it is open. */
@Composable
fun BoxScope.Sheet(open: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(open) {
        rise.animateTo(if (open) 1f else 0f, tween(if (open) MotionSpec.TURN_IN_MS else MotionSpec.TURN_OUT_MS, easing = if (open) MotionSpec.EaseOut else MotionSpec.EaseIn))
    }
    if (!open && rise.value == 0f) return
    BackHandler(enabled = open, onBack = onClose)

    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(0) }
    val shape = RoundedCornerShape(topStart = Og.wp(22), topEnd = Og.wp(22))
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = rise.value }.background(Color.Black.copy(alpha = 0.6f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
    )
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.86f)
            .onSizeChanged { height = it.height }
            // Before the first measurement it waits just out of sight.
            .graphicsLayer { translationY = (1f - rise.value) * (if (height > 0) height.toFloat() else 10_000f) }
            .clip(shape)
            .background(if (Og.colors.light) Color(0xFFFAFAFB) else Color(0xFF0B0B0D))
            .clickable(remember { MutableInteractionSource() }, null) { }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (rise.value < 0.8f) onClose() else scope.launch { rise.animateTo(1f, tween(MotionSpec.MOVE_MS)) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { rise.snapTo((rise.value - amount / height.coerceAtLeast(1)).coerceIn(0f, 1f)) }
                }
            },
    ) {
        Box(Modifier.padding(top = Og.wp(10)).align(Alignment.CenterHorizontally).size(Og.wp(44), Og.wp(5)).background(Og.colors.subtle.copy(alpha = 0.35f), CircleShape))
        content()
    }
}
