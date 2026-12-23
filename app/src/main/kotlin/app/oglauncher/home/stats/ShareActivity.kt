package app.oglauncher.home.stats

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.domain.usage.PeriodUsage
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.core.domain.week.recordedSince
import app.oglauncher.home.R
import app.oglauncher.home.focus.Choices
import app.oglauncher.home.focus.WideButton
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Makes a picture of the numbers, to save or to show off. */
@AndroidEntryPoint
class ShareActivity : ComponentActivity() {
    private val viewModel: StatsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        viewModel.refresh()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = state.settings.lightTheme
                isAppearanceLightNavigationBars = state.settings.lightTheme
            }
            OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme, state.settings.softTiles, TileStyle.named(state.settings.tileStyle)) { ShareScreen(state) }
        }
    }
}

private enum class CardKind(val title: Int) { TODAY(R.string.today), WEEK(R.string.week), MONTH(R.string.month), FOCUS(R.string.lock_page) }

@Composable
private fun ShareScreen(state: StatsState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(CardKind.WEEK) }
    var shape by rememberSaveable { mutableStateOf(CardShape.STORY) }
    var names by rememberSaveable { mutableStateOf(false) }
    var accentName by rememberSaveable { mutableStateOf<String?>(null) }
    val accent = Accent.named(accentName ?: state.settings.accent)
    val card = remember { ShareCard(context) }
    val picture = remember(state, kind, shape, names, accent) { card.draw(content(context, state, kind, names), shape, accent.color.toArgb()) }

    Column(Modifier.fillMaxSize().background(Og.colors.background).statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Og.wp(24), Og.wp(12)), Arrangement.spacedBy(Og.wp(14))) {
        BasicText(stringResource(R.string.share_title), style = Og.text(54f, FontWeight.Light))
        Image(
            picture.asImageBitmap(), stringResource(R.string.share_preview),
            Modifier.align(Alignment.CenterHorizontally).height(Og.wp(if (shape == CardShape.STORY) 480 else 360)).clip(Og.shape),
        )
        val kindNames = CardKind.entries.associateWith { stringResource(it.title) }
        Choices(CardKind.entries, kind, kindNames::getValue) { kind = it }
        val shapes = mapOf(CardShape.STORY to stringResource(R.string.shape_story), CardShape.SQUARE to stringResource(R.string.shape_square))
        Choices(CardShape.entries, shape, shapes::getValue) { shape = it }
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Og.wp(10))) {
            Accent.entries.forEach { option ->
                Box(
                    Modifier.size(Og.wp(58)).background(option.color, Og.shape).then(if (option == accent) Modifier.border(Og.wp(4), Og.colors.foreground, Og.shape) else Modifier)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { accentName = option.name }
                        .semantics { contentDescription = option.name; selected = option == accent },
                )
            }
        }
        if (kind != CardKind.FOCUS && shape == CardShape.STORY) {
            Row(
                Modifier.fillMaxWidth().tileSurface().toggleable(names, remember { MutableInteractionSource() }, null, role = Role.Switch) { names = it }.padding(Og.wp(16), Og.wp(14)),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                BasicText(stringResource(R.string.show_names), style = Og.text(21f, color = Og.colors.onTile))
                BasicText(stringResource(if (names) R.string.on else R.string.off), style = Og.text(21f, FontWeight.SemiBold, Og.colors.symbol(null)))
            }
        }
        WideButton(stringResource(R.string.share_picture), { scope.launch { send(context, picture) } }, filled = true)
        WideButton(stringResource(R.string.save_photo), {
            scope.launch {
                val saved = save(context, picture)
                Toast.makeText(context, if (saved) R.string.photo_saved else R.string.photo_failed, Toast.LENGTH_SHORT).show()
            }
        })
    }
}

private fun content(context: Context, state: StatsState, kind: CardKind, names: Boolean): CardContent {
    val today = LocalDate.now()
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    fun text(id: Int) = context.getString(id)
    fun weekdays(days: List<LocalDate>) = days.map { it.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) }
    val footer = text(R.string.card_footer)

    if (kind == CardKind.FOCUS) {
        val week = List(7) { today.minusDays(6L - it) }
        val done = state.locks.filter { it.completed }
        val perDay = week.map { day -> done.filter { it.date == day }.sumOf { it.minutes }.toLong() }
        return CardContent(
            text(R.string.card_focus), UsageSummary.duration(perDay.sum() * 60_000), text(R.string.focused_week), perDay, weekdays(week),
            listOf(
                state.focus.streakDays.toString() to text(R.string.day_streak),
                state.focus.completed.toString() to text(R.string.locks_done),
                UsageSummary.duration((done.maxOfOrNull { it.minutes } ?: 0) * 60_000L) to text(R.string.longest_lock),
            ),
            emptyList(), footer,
        )
    }
    val days = when (kind) {
        CardKind.TODAY -> state.month.takeLast(1)
        CardKind.WEEK -> state.month.takeLast(7)
        else -> state.month
    }
    val period = PeriodUsage.of(if (kind == CardKind.TODAY) days else days.recordedSince(state.recordingSince), today)
    val most = period.apps.firstOrNull()?.millis?.coerceAtLeast(1) ?: 1
    return CardContent(
        title = text(when (kind) { CardKind.TODAY -> R.string.card_today; CardKind.WEEK -> R.string.card_week; else -> R.string.card_month }),
        number = UsageSummary.duration(period.average),
        caption = text(if (kind == CardKind.TODAY) R.string.card_screen_time else R.string.card_a_day),
        bars = if (kind == CardKind.TODAY) days.firstOrNull()?.hours.orEmpty() else days.map { it.millis },
        barNames = if (kind == CardKind.WEEK) weekdays(days.map { it.date }) else emptyList(),
        facts = listOf(
            period.unlocksPerDay.toString() to text(if (kind == CardKind.TODAY) R.string.card_unlocks else R.string.fact_unlocks_day),
            UsageSummary.duration(period.longest) to text(R.string.fact_longest),
            state.focus.streakDays.toString() to text(R.string.day_streak),
        ),
        lines = if (names) period.apps.take(5).map { Triple(state.apps[it.packageName]?.label ?: text(R.string.removed_app), UsageSummary.duration(it.millis), it.millis.toFloat() / most) } else emptyList(),
        footer = footer,
    )
}

private suspend fun send(context: Context, picture: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        // Always the same file, so old pictures do not pile up.
        val file = File(File(context.cacheDir, "cards").apply { mkdirs() }, "og-launcher.png")
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.cards", file)
    }
    val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(intent, null))
}

private suspend fun save(context: Context, picture: Bitmap): Boolean = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    var uri: Uri? = null
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "og-launcher-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OG Launcher")
        }
        uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        checkNotNull(resolver.openOutputStream(checkNotNull(uri))).use { check(picture.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }.onFailure { uri?.let { half -> runCatching { resolver.delete(half, null, null) } } }.isSuccess
}
