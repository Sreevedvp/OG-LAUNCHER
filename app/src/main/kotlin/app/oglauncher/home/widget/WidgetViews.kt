package app.oglauncher.home.widget

import android.appwidget.AppWidgetProviderInfo
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import app.oglauncher.home.hub.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A live Android widget filling its tile. */
@Composable
fun WidgetFace(id: Int, widgets: Widgets, editing: Boolean, onHold: () -> Unit) {
    val info = remember(id) { widgets.info(id) }
    val hold by rememberUpdatedState(onHold)
    BoxWithConstraints(Modifier.fillMaxSize().tileSurface()) {
        if (info == null) {
            BasicText(stringResource(R.string.widget_gone), Modifier.align(Alignment.Center).padding(Og.wp(12)), style = Og.text(17f, color = Og.colors.onTileSubtle))
        } else {
            val width = maxWidth.value.toInt()
            val height = maxHeight.value.toInt()
            AndroidView(
                { context -> widgets.view(context, id, info).apply { setPadding(0, 0, 0, 0) } },
                Modifier.fillMaxSize(),
                update = { view ->
                    (view as? HoldableWidget)?.onHold = { hold() }
                    // Tells the widget how much room it has, so it can pick a fitting layout.
                    if (view.tag != width to height) {
                        view.tag = width to height
                        @Suppress("DEPRECATION")
                        view.updateAppWidgetSize(Bundle(), width, height, width, height)
                    }
                },
            )
        }
        // While editing, touches move the tile instead of using the widget.
        if (editing) Box(Modifier.matchParentSize().pointerInput(Unit) { })
    }
}

private class Choice(val info: AppWidgetProviderInfo, val app: String, val name: String)

/** Every widget on the phone, by app. */
@Composable
fun BoxScope.WidgetSheet(open: Boolean, widgets: Widgets, onClose: () -> Unit, onPick: (AppWidgetProviderInfo) -> Unit) = Sheet(open, onClose) {
    val context = LocalContext.current
    val choices by produceState<List<Choice>?>(null) {
        value = withContext(Dispatchers.IO) {
            val packages = context.packageManager
            widgets.available().map { info ->
                val app = runCatching { packages.getApplicationLabel(packages.getApplicationInfo(info.provider.packageName, 0)).toString() }.getOrDefault(info.provider.packageName)
                Choice(info, app, info.loadLabel(packages).orEmpty())
            }.sortedWith(compareBy({ it.app.lowercase() }, { it.name.lowercase() }))
        }
    }
    Column(Modifier.padding(horizontal = Og.wp(24), vertical = Og.wp(14)).navigationBarsPadding()) {
        BasicText(stringResource(R.string.widgets), Modifier.padding(bottom = Og.wp(10)), style = Og.text(44f, FontWeight.Light))
        val list = choices ?: return@Column
        if (list.isEmpty()) BasicText(stringResource(R.string.widgets_none), style = Og.text(21f, color = Og.colors.subtle))
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(Og.wp(10))) {
            items(list, key = { it.info.provider.flattenToString() }) { choice -> WidgetLine(choice) { onPick(choice.info) } }
        }
    }
}

@Composable
private fun WidgetLine(choice: Choice, onClick: () -> Unit) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, choice) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = choice.info.loadPreviewImage(context, 0) ?: choice.info.loadIcon(context, 0) ?: return@runCatching null
                val shrink = PREVIEW_PX.toFloat() / maxOf(drawable.intrinsicWidth, drawable.intrinsicHeight, 1)
                drawable.toBitmap((drawable.intrinsicWidth * shrink).toInt().coerceAtLeast(1), (drawable.intrinsicHeight * shrink).toInt().coerceAtLeast(1)).asImageBitmap()
            }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().tilt().tileSurface().clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(Og.wp(14)),
        Arrangement.spacedBy(Og.wp(16)), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Og.wp(92)), Alignment.Center) { picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
        Column(Modifier.weight(1f)) {
            BasicText(choice.name.ifBlank { choice.app }, style = Og.text(23f, color = Og.colors.onTile), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(choice.app, style = Og.text(18f, color = Og.colors.onTileSubtle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val PREVIEW_PX = 320
