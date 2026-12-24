package app.oglauncher.home.safety

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.domain.safety.CrashCause
import app.oglauncher.home.R
import app.oglauncher.home.focus.WideButton
import app.oglauncher.home.stats.Facts
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Crashes and what caused them. Uses no settings and no database, so it also works from safe mode. */
class CrashLogActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(0), androidx.activity.SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        setContent { OgTheme(Accent.Default, light = false, soft = true, TileStyle.DARK) { CrashLogScreen() } }
    }
}

@Composable
private fun CrashLogScreen() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val entries by produceState<List<CrashEntry>?>(null, version) { value = withContext(Dispatchers.IO) { CrashLog.read(context) } }
    var clearing by remember { mutableStateOf(false) }
    val list = entries ?: return
    val now = System.currentTimeMillis()
    val groups = remember(list) { list.groupBy { it.cause to it.signature }.values.toList() }

    LazyColumn(
        Modifier.fillMaxSize().background(Og.colors.background).statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(Og.wp(24), Og.wp(12), Og.wp(24), 32.dp), verticalArrangement = Arrangement.spacedBy(Og.wp(12)),
    ) {
        item {
            BasicText(stringResource(R.string.crash_log), style = Og.text(54f, FontWeight.Light))
            BasicText(stringResource(R.string.crash_log_help), Modifier.padding(bottom = Og.wp(16)), style = Og.text(19f, color = Og.colors.subtle))
            fun since(days: Int) = list.count { it.isCrash && now - it.at < days * 86_400_000L }.toString()
            Facts(since(1) to R.string.crash_day, since(7) to R.string.crash_week, list.count { !it.isCrash }.toString() to R.string.crash_stopped)
            if (list.isEmpty()) BasicText(stringResource(R.string.crash_none), style = Og.text(26f, FontWeight.Light))
        }
        items(groups, key = { it.first().at }) { CrashGroup(it) }
        if (list.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Og.wp(12))) {
                    WideButton(stringResource(R.string.crash_share), {
                        // Android refuses very large messages.
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, CrashLog.export(list).take(100_000))
                        context.startActivity(Intent.createChooser(send, null))
                    }, filled = true)
                    WideButton(stringResource(if (clearing) R.string.delete_sure else R.string.crash_clear), {
                        if (clearing) {
                            CrashLog.clear(context)
                            version++
                        }
                        clearing = !clearing
                    })
                }
            }
        }
    }
}

/** The same crash, however often it happened. */
@Composable
private fun CrashGroup(group: List<CrashEntry>) {
    val newest = group.first()
    var open by remember { mutableStateOf(false) }
    val time = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault()) }
    Column(
        Modifier.fillMaxWidth().tileSurface().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { open = !open }.padding(Og.wp(16), Og.wp(14)),
        Arrangement.spacedBy(Og.wp(5)),
    ) {
        BasicText(stringResource(titleOf(newest.cause)), style = Og.text(23f, FontWeight.SemiBold, Og.colors.onTile))
        BasicText(stringResource(adviceOf(newest.cause)), style = Og.text(18f, color = Og.colors.onTileSubtle))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            BasicText(time.format(Instant.ofEpochMilli(newest.at)), style = Og.text(17f, color = Og.colors.onTileSubtle))
            BasicText(pluralStringResource(R.plurals.crash_times, group.size, group.size), style = Og.text(17f, FontWeight.SemiBold, Og.colors.symbol(null)))
        }
        if (open) {
            BasicText(newest.signature, Modifier.padding(top = Og.wp(8)), style = Og.text(18f, FontWeight.SemiBold, Og.colors.onTile))
            SelectionContainer {
                BasicText(newest.details.take(4_000), style = Og.text(14f, color = Og.colors.onTileSubtle).copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}

private fun titleOf(cause: CrashCause) = when (cause) {
    CrashCause.DAMAGED_DATA -> R.string.cause_data
    CrashCause.OUT_OF_MEMORY -> R.string.cause_memory
    CrashCause.STORAGE_FULL -> R.string.cause_storage
    CrashCause.PERMISSION -> R.string.cause_permission
    CrashCause.BACKGROUND -> R.string.cause_background
    CrashCause.FROZE -> R.string.cause_froze
    CrashCause.STOPPED -> R.string.cause_stopped
    CrashCause.NATIVE -> R.string.cause_native
    CrashCause.BUG -> R.string.cause_bug
}

private fun adviceOf(cause: CrashCause) = when (cause) {
    CrashCause.DAMAGED_DATA -> R.string.advice_data
    CrashCause.OUT_OF_MEMORY -> R.string.advice_memory
    CrashCause.STORAGE_FULL -> R.string.advice_storage
    CrashCause.PERMISSION -> R.string.advice_permission
    CrashCause.BACKGROUND, CrashCause.STOPPED -> R.string.advice_background
    CrashCause.FROZE, CrashCause.NATIVE, CrashCause.BUG -> R.string.advice_bug
}
