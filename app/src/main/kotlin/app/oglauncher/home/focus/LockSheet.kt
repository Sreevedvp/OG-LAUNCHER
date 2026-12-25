package app.oglauncher.home.focus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import app.oglauncher.home.hub.Sheet

/** Lock mode straight from Start: how long, which apps, go. */
@Composable
fun BoxScope.LockSheet(open: Boolean, onClose: () -> Unit) = Sheet(open, onClose) {
    val model: FocusViewModel = hiltViewModel()
    val state by model.state.collectAsStateWithLifecycle()
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var picking by remember { mutableStateOf(false) }
    BackHandler(enabled = picking) { picking = false }
    Column(Modifier.padding(horizontal = Og.wp(24), vertical = Og.wp(14)).navigationBarsPadding()) {
        if (picking) PickApps(state, model) { picking = false } else Setup(state, model, minutes, { minutes = it }, { picking = true }, onClose)
    }
}

@Composable
private fun ColumnScope.Setup(
    state: FocusState,
    model: FocusViewModel,
    minutes: Int,
    onMinutes: (Int) -> Unit,
    onPick: () -> Unit,
    onStarted: () -> Unit,
) {
    var ready by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        BasicText(stringResource(R.string.lock_mode), style = Og.text(44f, FontWeight.Light))
        BasicText(stringResource(R.string.lock_mode_help), Modifier.padding(bottom = Og.wp(8)), style = Og.text(19f, color = Og.colors.subtle))
        Choices(listOf(5, 15, 25, 45, 60, 90, 120, 240), minutes, ::lengthName, onMinutes)
        val names = state.apps.filter { it.packageName in state.allowed && it.packageName !in model.always }.map { it.label }.distinct()
        Row(
            Modifier.padding(top = Og.wp(18)).fillMaxWidth().tilt().tileSurface()
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onPick).padding(Og.wp(16), Og.wp(14)),
            Arrangement.spacedBy(Og.wp(12)), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(R.string.allowed_apps), style = Og.text(17f, color = Og.colors.onTileSubtle))
                BasicText(
                    if (names.isEmpty()) stringResource(R.string.lock_apps_none) else names.joinToString(", "),
                    style = Og.text(21f, color = Og.colors.onTile), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            BasicText("+ " + stringResource(R.string.add_apps), style = Og.text(21f, FontWeight.SemiBold, Og.colors.symbol(null)))
        }
        PlayerSwitch(state.settings.lockPlayer) { model.setPlayer(it) }
        Requirements(model, state.settings.lockPlayer) { ready = it }
    }
    WideButton(stringResource(R.string.start_lock), { model.startLock(minutes, onStarted) }, Modifier.padding(top = Og.wp(16)), filled = true, enabled = ready)
}

@Composable
private fun ColumnScope.PickApps(state: FocusState, model: FocusViewModel, onDone: () -> Unit) {
    BasicText(stringResource(R.string.allowed_apps), style = Og.text(40f, FontWeight.Light))
    BasicText(stringResource(R.string.allowed_help), Modifier.padding(bottom = Og.wp(14)), style = Og.text(18f, color = Og.colors.subtle))
    LazyColumn(Modifier.weight(1f, fill = false)) {
        items(state.apps.filter { it.packageName !in model.always }, key = { it.key }) { app ->
            CheckLine(app, app.packageName in state.allowed) { model.allow(app, it) }
        }
    }
    WideButton(stringResource(R.string.done), onDone, Modifier.padding(top = Og.wp(12)), filled = true)
}

fun lengthName(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}½h"
}

/** Turns the locked phone into a music player. */
@Composable
fun PlayerSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.padding(top = Og.wp(10)).fillMaxWidth().tileSurface()
        .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange).padding(Og.wp(16), Og.wp(14)),
    Arrangement.spacedBy(Og.wp(12)), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        BasicText(stringResource(R.string.mp3_mode), style = Og.text(21f, color = Og.colors.onTile))
        BasicText(stringResource(R.string.mp3_mode_help), style = Og.text(17f, color = Og.colors.onTileSubtle))
    }
    BasicText(stringResource(if (on) R.string.on else R.string.off), style = Og.text(21f, FontWeight.SemiBold, if (on) Og.colors.symbol(null) else Og.colors.onTileSubtle))
}
