package app.oglauncher.home.settings

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.BackupRepository
import app.oglauncher.core.data.History
import app.oglauncher.core.data.LockedNow
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import app.oglauncher.home.focus.Choices
import app.oglauncher.home.live.LiveStore
import app.oglauncher.home.live.OgNotificationListener
import app.oglauncher.home.safety.CrashLogActivity
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val history: History,
    private val backups: BackupRepository,
    private val live: LiveStore,
) : ViewModel() {
    /** What the last backup action came to, as a text to show. */
    var backupResult by mutableStateOf<Int?>(null)
        private set

    fun saveBackup(to: Uri, csv: Boolean) = backup(R.string.backup_failed) {
        // "wt" also empties a longer file that was there before.
        checkNotNull(context.contentResolver.openOutputStream(to, "wt")).use { if (csv) backups.saveCsv(it) else backups.save(it) }
        R.string.backup_saved
    }

    fun restoreBackup(from: Uri) = backup(R.string.backup_bad) {
        checkNotNull(context.contentResolver.openInputStream(from)).use { backups.restore(it) }
        R.string.backup_restored
    }

    private fun backup(failed: Int, action: suspend () -> Int) = viewModelScope.launch {
        backupResult = R.string.backup_busy
        backupResult = try {
            withContext(Dispatchers.IO) { action() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: LockedNow) {
            R.string.backup_locked
        } catch (e: Exception) {
            Log.w("Backup", "Failed", e)
            failed
        }
    }

    val settings = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, OgSettings())
    fun setAccent(accent: Accent) = viewModelScope.launch { repository.setAccent(accent.name) }
    fun setLight(light: Boolean) = viewModelScope.launch { repository.setLightTheme(light) }
    fun setMoreTiles(more: Boolean) = viewModelScope.launch { repository.setMoreTiles(more) }
    fun setSoftTiles(on: Boolean) = viewModelScope.launch { repository.setSoftTiles(on) }
    fun setTileStyle(style: TileStyle) = viewModelScope.launch { repository.setTileStyle(style.name) }
    fun setLiveTiles(on: Boolean) = viewModelScope.launch { repository.setLiveTiles(on) }
    fun setHideText(on: Boolean) = viewModelScope.launch { repository.setHideMessageText(on) }
    fun setIsland(on: Boolean) = viewModelScope.launch { repository.setIsland(on) }
    fun setWeeklyReview(on: Boolean) = viewModelScope.launch { repository.setWeeklyReview(on) }
    fun setOwnNavBar(on: Boolean) = viewModelScope.launch { repository.setOwnNavBar(on) }
    fun setKeepMonths(months: Int) = viewModelScope.launch {
        repository.setKeepMonths(months)
        history.prune()
    }
    fun deleteHistory() = viewModelScope.launch {
        history.deleteAll()
        live.forgetMusic()
    }
    fun setPhotos(uris: Set<String>) = viewModelScope.launch { repository.setPhotos(uris) }
}

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {
    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = settings.lightTheme
                isAppearanceLightNavigationBars = settings.lightTheme
            }
            OgTheme(Accent.named(settings.accent), settings.lightTheme, settings.softTiles, TileStyle.named(settings.tileStyle)) {
                SettingsScreen(settings, viewModel)
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: OgSettings,
    model: SettingsViewModel,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Og.colors.background)
            .statusBarsPadding()
            // Before scrolling, so nothing can end up below the navigation buttons.
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Og.wp(24), vertical = Og.wp(12)),
    ) {
        BasicText(stringResource(R.string.settings_header), style = Og.text(20f, FontWeight.SemiBold))
        BasicText(stringResource(R.string.settings_title), Modifier.offset(x = -Og.wp(3)), style = Og.text(60f, FontWeight.Light), maxLines = 1, softWrap = false)
        Spacer(Modifier.height(Og.wp(18)))
        HomeSection()
        Heading(R.string.accent_colour)
        AccentPicker(Accent.named(settings.accent)) { model.setAccent(it) }
        Toggle(R.string.light_background, settings.lightTheme) { model.setLight(it) }
        Heading(R.string.block_style)
        StylePicker(TileStyle.named(settings.tileStyle)) { model.setTileStyle(it) }
        Spacer(Modifier.height(Og.wp(10)))
        Help(R.string.dark_tiles_help)
        Toggle(R.string.soft_tiles, settings.softTiles) { model.setSoftTiles(it) }
        Toggle(R.string.more_tiles, settings.moreTiles) { model.setMoreTiles(it) }
        Help(R.string.more_tiles_help)
        LiveSection(settings, model)
        Toggle(R.string.weekly_review, settings.weeklyReview) { model.setWeeklyReview(it) }
        Help(R.string.weekly_review_help)
        Toggle(R.string.island, settings.island) { model.setIsland(it) }
        Help(R.string.island_help)
        Toggle(R.string.own_nav_bar, settings.ownNavBar) { model.setOwnNavBar(it) }
        Help(R.string.own_nav_bar_help)
        HistorySection(settings, model)
        BackupSection(model)
        Heading(R.string.crash_log)
        Help(R.string.crash_log_help)
        val context = LocalContext.current
        TextButton(stringResource(R.string.crash_open)) { context.startActivity(Intent(context, CrashLogActivity::class.java)) }
        Spacer(Modifier.height(Og.wp(48)))
    }
}

@Composable
private fun HomeSection() {
    val context = LocalContext.current
    val roles = remember { context.getSystemService(RoleManager::class.java) }
    var isHome by remember { mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_HOME)) }
    LifecycleResumeEffect(Unit) {
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(StartActivityForResult()) {
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
    }
    BasicText(
        stringResource(if (isHome) R.string.home_is_set else R.string.home_not_set),
        style = Og.text(22f, color = Og.colors.subtle),
    )
    TextButton(stringResource(if (isHome) R.string.change_home else R.string.set_home)) {
        if (isHome) {
            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } else {
            request.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
        }
    }
    if (!isHome) {
        TextButton(stringResource(R.string.preview)) {
            context.startActivity(Intent(context, app.oglauncher.home.MainActivity::class.java))
        }
    }
}

@Composable
private fun TextButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(top = Og.wp(14))
            .tilt()
            .border(Og.wp(2.5f), Og.colors.foreground, Og.shape)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .padding(Og.wp(18), Og.wp(9)),
    ) { BasicText(text, style = Og.text(22f, FontWeight.SemiBold)) }
}

@Composable
private fun Heading(text: Int) = BasicText(
    stringResource(text),
    Modifier.padding(top = Og.wp(30), bottom = Og.wp(12)),
    style = Og.text(22f, color = Og.colors.subtle),
)

@Composable
private fun AccentPicker(current: Accent, onPick: (Accent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Og.wp(12))) {
        Accent.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Og.wp(12))) {
                row.forEach { accent ->
                    Box(
                        Modifier
                            .tilt()
                            .size(Og.wp(99))
                            .background(accent.color, Og.shape)
                            .then(if (accent == current) Modifier.border(Og.wp(5), Og.colors.foreground, Og.shape) else Modifier)
                            .clickable(remember { MutableInteractionSource() }, null) { onPick(accent) }
                            .semantics {
                                contentDescription = accent.name
                                selected = accent == current
                            },
                    )
                }
            }
        }
    }
}

/** The rectangular Windows Phone switch. */
@Composable
private fun Toggle(label: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange)
            .padding(top = Og.wp(26), bottom = Og.wp(8)),
    ) {
        BasicText(stringResource(label), style = Og.text(20f, color = Og.colors.subtle))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            BasicText(stringResource(if (on) R.string.on else R.string.off), style = Og.text(32f))
            Box(Modifier.size(Og.wp(87), Og.wp(36))) {
                Box(
                    Modifier.fillMaxSize().padding(vertical = Og.wp(2)).border(Og.wp(2.5f), Og.colors.foreground)
                        .padding(Og.wp(5)).background(if (on) Og.colors.accent else Og.colors.background),
                )
                Box(
                    Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                        .size(Og.wp(18), Og.wp(36)).background(Og.colors.background)
                        .padding(horizontal = Og.wp(3)).background(Og.colors.foreground),
                )
            }
        }
    }
}

@Composable
private fun Help(text: Int) = BasicText(stringResource(text), style = Og.text(19f, color = Og.colors.subtle))

private const val MAX_PHOTOS = 9

@Composable
private fun LiveSection(settings: OgSettings, model: SettingsViewModel) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(hasNotificationAccess(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = hasNotificationAccess(context)
        onPauseOrDispose { }
    }
    val pick = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) {
            // Without this, access to the photos would end when the app restarts.
            val kept = uris.filter { uri ->
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
            }
            settings.photos.map(android.net.Uri::parse).filter { it !in kept }.forEach { old ->
                runCatching { context.contentResolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            model.setPhotos(kept.mapTo(HashSet()) { it.toString() })
        }
    }

    Toggle(R.string.live_tiles, settings.liveTiles) { model.setLiveTiles(it) }
    Help(R.string.live_tiles_help)
    if (!settings.liveTiles) return
    if (allowed) {
        Toggle(R.string.hide_text, settings.hideMessageText) { model.setHideText(it) }
    } else {
        Spacer(Modifier.height(Og.wp(18)))
        Help(R.string.notification_help)
    }
    TextButton(stringResource(if (allowed) R.string.notification_access_change else R.string.notification_access)) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    TextButton(if (settings.photos.isEmpty()) stringResource(R.string.choose_photos) else stringResource(R.string.change_photos, settings.photos.size)) {
        pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    }
}

private fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(ComponentName(context, OgNotificationListener::class.java).packageName)

@Composable
private fun StylePicker(current: TileStyle, onPick: (TileStyle) -> Unit) {
    val names = mapOf(TileStyle.COLOUR to R.string.style_colour, TileStyle.DARK to R.string.style_dark, TileStyle.ACCENT to R.string.style_accent)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Og.wp(10))) {
        TileStyle.entries.forEach { style ->
            val on = style == current
            Box(
                Modifier.weight(1f).tilt().background(if (on) Og.colors.accent else Og.colors.tile, Og.shape)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onPick(style) }
                    .semantics { selected = on }.padding(vertical = Og.wp(14)),
                Alignment.Center,
            ) { BasicText(stringResource(names.getValue(style)), style = Og.text(20f, FontWeight.SemiBold, if (on) androidx.compose.ui.graphics.Color.White else Og.colors.onTile)) }
        }
    }
}

@Composable
private fun HistorySection(settings: OgSettings, model: SettingsViewModel) {
    // Shortening the time deletes at once, so it asks first, like deleting everything.
    var shorter by remember { mutableStateOf<Int?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    val names = mapOf(0 to stringResource(R.string.keep_all), 12 to stringResource(R.string.keep_year), 3 to stringResource(R.string.keep_quarter))
    Heading(R.string.history)
    Help(R.string.history_help)
    Choices(names.keys.toList(), shorter ?: settings.keepMonths, names::getValue) { months ->
        val now = settings.keepMonths
        if (months != 0 && (now == 0 || months < now)) {
            shorter = months
        } else {
            shorter = null
            model.setKeepMonths(months)
        }
    }
    shorter?.let { months ->
        TextButton(stringResource(R.string.keep_confirm, names.getValue(months))) {
            model.setKeepMonths(months)
            shorter = null
        }
    }
    TextButton(stringResource(if (deleting) R.string.delete_sure else R.string.delete_history)) {
        if (deleting) {
            model.deleteHistory()
            deleted = true
        }
        deleting = !deleting
    }
    if (deleting) Help(R.string.delete_help)
    if (deleted) Help(R.string.delete_done)
}


@Composable
private fun BackupSection(model: SettingsViewModel) {
    var chosen by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri -> uri?.let { model.saveBackup(it, csv = false) } }
    val table = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri -> uri?.let { model.saveBackup(it, csv = true) } }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri -> chosen = uri }
    Heading(R.string.backup)
    // Everything that changes takes the place of something, so nothing appears below the edge of the screen.
    BasicText(
        stringResource(if (chosen != null) R.string.backup_replace else model.backupResult ?: R.string.backup_help),
        style = Og.text(19f, color = if (chosen != null || model.backupResult != null) Og.colors.foreground else Og.colors.subtle),
    )
    val uri = chosen
    if (uri != null) {
        TextButton(stringResource(R.string.backup_replace_yes)) {
            model.restoreBackup(uri)
            chosen = null
        }
        TextButton(stringResource(R.string.cancel)) { chosen = null }
    } else {
        TextButton(stringResource(R.string.backup_save)) { save.launch("og-launcher-${LocalDate.now()}.json") }
        TextButton(stringResource(R.string.backup_csv)) { table.launch("og-launcher-usage-${LocalDate.now()}.csv") }
        // Some file apps do not know JSON files, so any file may be picked. Its content is checked.
        TextButton(stringResource(R.string.backup_restore)) { open.launch(arrayOf("*/*")) }
    }
}
