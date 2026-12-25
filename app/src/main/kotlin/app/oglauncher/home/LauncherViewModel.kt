package app.oglauncher.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.LimitRepository
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.SystemApps
import app.oglauncher.core.data.SystemRole
import app.oglauncher.core.data.TileRepository
import app.oglauncher.core.data.UsageRepository
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.data.db.FolderRow
import app.oglauncher.core.data.db.WidgetKey
import app.oglauncher.core.domain.apps.AppIndex
import app.oglauncher.core.domain.apps.LetterGroup
import app.oglauncher.core.domain.tiles.TileSize
import app.oglauncher.home.art.AppArtLoader
import app.oglauncher.home.focus.GuardService
import app.oglauncher.home.live.LiveContent
import app.oglauncher.home.live.LiveStore
import app.oglauncher.home.live.LiveTiles
import app.oglauncher.home.live.OgNotificationListener
import app.oglauncher.home.stats.StatsActivity
import app.oglauncher.home.widget.Widgets
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A folder is a tile too: [app] then carries its key and name, and [inside] its apps. */
data class StartTile(val app: AppRow, val size: TileSize, val showsDate: Boolean, val inside: List<AppRow> = emptyList()) {
    val isFolder: Boolean get() = FolderRow.isKey(app.key)
    val widgetId: Int? get() = WidgetKey.idOf(app.key)
}

data class LauncherState(
    val settings: OgSettings = OgSettings(),
    val apps: List<AppRow> = emptyList(),
    val groups: List<LetterGroup<AppRow>> = emptyList(),
    val tiles: List<StartTile> = emptyList(),
    val loaded: Boolean = false,
) {
    val columns: Int get() = if (settings.moreTiles) 6 else 4
    val pinned: Set<String> = tiles.flatMapTo(HashSet()) { tile -> tile.inside.map { it.key } + tile.app.key }
}

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val tileRepository: TileRepository,
    private val usageRepository: UsageRepository,
    private val lockRepository: LockRepository,
    private val limitRepository: LimitRepository,
    @param:ApplicationContext private val context: Context,
    settingsRepository: SettingsRepository,
    private val systemApps: SystemApps,
    liveTiles: LiveTiles,
    val liveStore: LiveStore,
    val art: AppArtLoader,
    val widgets: Widgets,
) : ViewModel() {

    val state: StateFlow<LauncherState> = combine(
        appRepository.installed.distinctUntilChanged().onEach { art.refresh() },
        combine(tileRepository.tiles, tileRepository.folders, ::Pair),
        settingsRepository.settings,
    ) { apps, (rows, folders), settings ->
        val byKey = apps.associateBy { it.key }
        val calendar = systemApps.packageFor(SystemRole.CALENDAR)
        LauncherState(
            settings = settings,
            apps = apps,
            groups = AppIndex.group(apps) { it.label },
            tiles = rows.filter { it.folder == null }.mapNotNull { tile ->
                WidgetKey.idOf(tile.appKey)?.let { id -> return@mapNotNull StartTile(AppRow(tile.appKey, "", "", widgets.label(id), false, 0), tile.size, false) }
                folders.firstOrNull { it.key == tile.appKey }?.let { folder ->
                    val inside = rows.filter { it.folder == folder.key }.mapNotNull { byKey[it.appKey] }
                    // With every app in it uninstalled there is nothing to show.
                    if (inside.isEmpty()) return@mapNotNull null
                    return@mapNotNull StartTile(AppRow(folder.key, "", "", folder.name, false, 0), tile.size, false, inside)
                }
                byKey[tile.appKey]?.let { StartTile(it, tile.size, showsDate = it.packageName == calendar) }
            },
            loaded = apps.isNotEmpty(),
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherState())

    /** Collected only while Start is on screen. */
    val live: StateFlow<LiveContent> = liveTiles.content.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), LiveContent())

    val lock: StateFlow<RunningLock?> = lockRepository.running.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Shown on the locked Start besides the chosen apps. */
    val essentials: Set<String> by lazy { setOfNotNull(systemApps.packageFor(SystemRole.PHONE), systemApps.packageFor(SystemRole.CLOCK)) }
    val musicApp: String? by lazy { systemApps.packageFor(SystemRole.MUSIC) }

    /** Brings the guard back if the phone stopped it. */
    fun guard() = viewModelScope.launch {
        OgNotificationListener.reconnect(context, liveStore)
        lockRepository.checkpoint()
        if (lockRepository.running.first() != null || limitRepository.rules.first().isNotEmpty()) GuardService.ensure(context)
    }

    fun askToExit() = viewModelScope.launch { lockRepository.askToExit() }
    fun stayLocked() = viewModelScope.launch { lockRepository.stay() }
    fun endLock() = viewModelScope.launch { lockRepository.endEarly() }

    init {
        appRepository.start()
    }

    fun refreshUsage() = viewModelScope.launch { usageRepository.refresh() }
    fun pin(app: AppRow) = viewModelScope.launch { tileRepository.pin(app.key) }
    fun pinWidget(id: Int, size: TileSize) = viewModelScope.launch { tileRepository.pinWidget(id, size) }
    fun unpin(app: AppRow) = viewModelScope.launch {
        tileRepository.unpin(app.key)
        WidgetKey.idOf(app.key)?.let(widgets::delete)
    }
    fun resize(tile: StartTile) = viewModelScope.launch { tileRepository.resize(tile.app.key, if (tile.widgetId != null) tile.size.nextForWidget() else tile.size.next(allowHero = tile.app.activityName == StatsActivity::class.java.name)) }
    fun reorder(keys: List<String>) = viewModelScope.launch { tileRepository.reorder(keys) }
    fun createFolder(name: String, first: String) = viewModelScope.launch { tileRepository.createFolder(name, first) }
    fun renameFolder(folder: String, name: String) = viewModelScope.launch { tileRepository.rename(folder, name) }
    fun putInFolder(app: AppRow, folder: String) = viewModelScope.launch { tileRepository.putInFolder(app.key, folder) }
    fun takeOut(app: AppRow, folder: String) = viewModelScope.launch { tileRepository.takeOut(app.key, folder) }
}
