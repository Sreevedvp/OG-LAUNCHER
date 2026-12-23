package app.oglauncher.home.start

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OnBlock
import app.oglauncher.core.design.block
import app.oglauncher.core.design.tilt
import app.oglauncher.core.domain.tiles.TileSize
import app.oglauncher.home.R
import app.oglauncher.home.StartTile
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt
import app.oglauncher.home.focus.CheckLine
import app.oglauncher.home.focus.WideButton
import app.oglauncher.home.hub.Sheet

/** Small versions of the first apps inside. */
@Composable
fun BoxScope.FolderFace(inside: List<AppRow>, size: TileSize) {
    val (columns, side) = when (size) {
        TileSize.SMALL -> 2 to 25f
        TileSize.MEDIUM -> 3 to 36f
        else -> 6 to 42f
    }
    val rows = 2
    Column(Modifier.align(if (size == TileSize.SMALL) Alignment.Center else Alignment.TopCenter).padding(Og.wp(if (size == TileSize.SMALL) 0f else 13f)), Arrangement.spacedBy(Og.wp(6))) {
        inside.take(columns * rows).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Og.wp(6))) {
                row.forEach { app ->
                    val art = rememberAppArt(app)
                    Box(Modifier.size(Og.wp(side)).block(art?.block)) { AppSymbol(art, Og.wp(side * 0.58f)) }
                }
            }
        }
    }
}

/** What is in a folder: open an app, rename, add and take out. */
@Composable
fun BoxScope.FolderSheet(
    folder: StartTile?,
    apps: List<AppRow>,
    onClose: () -> Unit,
    onOpen: (AppRow) -> Unit,
    onRename: (String) -> Unit,
    onAdd: (AppRow) -> Unit,
    onTakeOut: (AppRow) -> Unit,
) {
    // Keeps showing the folder while the sheet slides away.
    var last by remember { mutableStateOf(folder) }
    if (folder != null) last = folder
    Sheet(folder != null, onClose) {
        val shown = last ?: return@Sheet
        var editing by remember(shown.app.key) { mutableStateOf(false) }
        var adding by remember(shown.app.key) { mutableStateOf(false) }
        BackHandler(enabled = editing || adding) { if (adding) adding = false else editing = false }
        Column(Modifier.padding(horizontal = Og.wp(24), vertical = Og.wp(14)).navigationBarsPadding().imePadding(), Arrangement.spacedBy(Og.wp(14))) {
            if (editing) NameField(shown.app.label, onRename) else BasicText(shown.app.label, style = Og.text(44f, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (adding) {
                val inside = shown.inside.mapTo(HashSet()) { it.key }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(apps, key = { it.key }) { app -> CheckLine(app, app.key in inside) { if (it) onAdd(app) else onTakeOut(app) } }
                }
                WideButton(stringResource(R.string.done), { adding = false }, filled = true)
            } else {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Og.wp(12))) {
                    shown.inside.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Og.wp(12))) {
                            row.forEach { app -> FolderApp(app, editing, Modifier.weight(1f), { onOpen(app) }) { onTakeOut(app) } }
                            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Og.wp(12))) {
                    WideButton(stringResource(R.string.add_apps), { adding = true }, Modifier.weight(1f))
                    WideButton(stringResource(if (editing) R.string.done else R.string.edit), { editing = !editing }, Modifier.weight(1f), filled = editing)
                }
            }
        }
    }
}

@Composable
private fun FolderApp(app: AppRow, editing: Boolean, modifier: Modifier, onOpen: () -> Unit, onTakeOut: () -> Unit) {
    val art = rememberAppArt(app)
    val takeOut = stringResource(R.string.take_out, app.label)
    OnBlock {
        Box(
            modifier.aspectRatio(1f).tilt().block(art?.block)
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = { if (editing) onTakeOut() else onOpen() })
                .semantics { contentDescription = if (editing) takeOut else app.label },
        ) {
            AppSymbol(art, Og.wp(50))
            BasicText(app.label, Modifier.align(Alignment.BottomStart).padding(Og.wp(9)), style = Og.text(17f, FontWeight.SemiBold, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (editing) {
                Box(Modifier.align(Alignment.TopEnd).padding(Og.wp(6)).size(Og.wp(32)).background(Color.White, CircleShape), Alignment.Center) {
                    BasicText("×", style = Og.text(24f, FontWeight.SemiBold, Color.Black))
                }
            }
        }
    }
}

@Composable
private fun NameField(name: String, onRename: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.folder_name)
    BasicTextField(
        text,
        {
            text = it.take(30)
            if (text.isNotBlank()) onRename(text.trim())
        },
        Modifier.fillMaxWidth().border(Og.wp(2.5f), Og.colors.accent, Og.shape).padding(Og.wp(14), Og.wp(8)).semantics { contentDescription = label },
        textStyle = Og.text(38f, FontWeight.Light), singleLine = true, cursorBrush = SolidColor(Og.colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() },
    )
}

/** Where should this tile go? */
@Composable
fun BoxScope.ChooseFolder(tile: StartTile?, folders: List<StartTile>, onClose: () -> Unit, onNew: (StartTile) -> Unit, onPick: (StartTile, StartTile) -> Unit) = Sheet(tile != null, onClose) {
    Column(Modifier.padding(horizontal = Og.wp(24), vertical = Og.wp(14)).navigationBarsPadding(), Arrangement.spacedBy(Og.wp(12))) {
        BasicText(stringResource(R.string.put_in_folder), style = Og.text(40f, FontWeight.Light))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Og.wp(12))) {
            folders.forEach { folder -> WideButton(folder.app.label, { tile?.let { onPick(it, folder) } }) }
        }
        WideButton(stringResource(R.string.new_folder), { tile?.let(onNew) }, filled = true)
    }
}
