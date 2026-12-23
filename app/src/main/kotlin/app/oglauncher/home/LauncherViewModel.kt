package app.oglauncher.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.SystemApps
import app.oglauncher.core.data.SystemRole
import app.oglauncher.core.data.TileRepository
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.domain.apps.AppIndex
import app.oglauncher.core.domain.apps.LetterGroup
import app.oglauncher.core.domain.tiles.TilePacker
import app.oglauncher.core.domain.tiles.TilePosition
import app.oglauncher.core.domain.tiles.TileSize
import app.oglauncher.home.art.AppArtLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StartTile(val app: AppRow, val size: TileSize, val position: TilePosition, val showsDate: Boolean)

data class LauncherState(
    val settings: OgSettings = OgSettings(),
    val apps: List<AppRow> = emptyList(),
    val groups: List<LetterGroup<AppRow>> = emptyList(),
    val tiles: List<StartTile> = emptyList(),
    val columns: Int = 6,
    val rows: Int = 0,
    val loaded: Boolean = false,
) {
    val pinned: Set<String> = tiles.mapTo(HashSet()) { it.app.key }
}

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val tileRepository: TileRepository,
    settingsRepository: SettingsRepository,
    private val systemApps: SystemApps,
    val art: AppArtLoader,
) : ViewModel() {

    val state: StateFlow<LauncherState> = combine(
        appRepository.installed.distinctUntilChanged().onEach { art.refresh() },
        tileRepository.tiles,
        settingsRepository.settings,
    ) { apps, tiles, settings ->
        val columns = if (settings.moreTiles) 6 else 4
        val byKey = apps.associateBy { it.key }
        val shown = tiles.filter { it.appKey in byKey }
        val sizes = shown.map { it.size }
        val positions = TilePacker.pack(sizes, columns)
        val calendar = systemApps.packageFor(SystemRole.CALENDAR)
        LauncherState(
            settings = settings,
            apps = apps,
            groups = AppIndex.group(apps) { it.label },
            tiles = shown.mapIndexed { index, tile ->
                val app = byKey.getValue(tile.appKey)
                StartTile(app, tile.size, positions[index], showsDate = app.packageName == calendar)
            },
            columns = columns,
            rows = TilePacker.rowCount(sizes, positions),
            loaded = apps.isNotEmpty(),
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherState())

    init {
        appRepository.start()
    }

    fun pin(app: AppRow) = viewModelScope.launch { tileRepository.pin(app.key) }
    fun unpin(app: AppRow) = viewModelScope.launch { tileRepository.unpin(app.key) }
    fun resize(tile: StartTile) = viewModelScope.launch { tileRepository.resize(tile.app.key, tile.size.next()) }
}
