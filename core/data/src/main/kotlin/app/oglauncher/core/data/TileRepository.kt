package app.oglauncher.core.data

import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.data.db.FolderRow
import app.oglauncher.core.data.db.TileDao
import app.oglauncher.core.data.db.TileRow
import app.oglauncher.core.data.db.WidgetKey
import app.oglauncher.core.domain.tiles.TileSize
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class TileRepository @Inject constructor(
    private val dao: TileDao,
    private val settings: SettingsRepository,
    private val systemApps: SystemApps,
) {
    val tiles: Flow<List<TileRow>> = dao.observe()

    suspend fun pin(appKey: String) = dao.pin(appKey, TileSize.MEDIUM)
    suspend fun unpin(appKey: String) = if (FolderRow.isKey(appKey)) dao.removeFolder(appKey) else dao.unpin(appKey)
    val folders: Flow<List<FolderRow>> = dao.observeFolders()

    suspend fun createFolder(name: String, first: String) = dao.createFolder(FolderRow(FolderRow.PREFIX + UUID.randomUUID(), name), first)
    suspend fun rename(folder: String, name: String) = dao.saveFolder(FolderRow(folder, name))
    suspend fun putInFolder(appKey: String, folder: String) = dao.putInFolder(appKey, folder)
    suspend fun takeOut(appKey: String, folder: String) = dao.takeOut(appKey, folder)
    suspend fun resize(appKey: String, size: TileSize) = dao.resize(appKey, size)
    suspend fun pinWidget(id: Int, size: TileSize) = dao.pin(WidgetKey.of(id), size)
    suspend fun reorder(appKeys: List<String>) = dao.reorder(appKeys)

    /** The first Start screen, arranged like a new Lumia. Runs once, so unpinned tiles stay gone. */
    internal suspend fun fillStartOnce(apps: List<AppRow>) {
        if (settings.startWasFilled()) return
        val byPackage = apps.associateBy { it.packageName }
        val found = firstStart.mapNotNull { (role, size) ->
            systemApps.packageFor(role)?.let(byPackage::get)?.let { it.key to size }
        }.distinctBy { it.first }
        // Four small tiles fill one row beside a medium tile, eight fill two. Anything else leaves a hole.
        val small = found.filter { it.second == TileSize.SMALL }
        val dropped = small.drop(if (small.size >= 8) 8 else 4).toSet()
        val rows = (found - dropped).mapIndexed { index, (key, size) -> TileRow(key, size, index) }
        dao.add(rows)
        settings.setStartFilled()
    }

    /** Puts the big Tally preview at the top, once. People who remove it are not asked again. */
    internal suspend fun placeHeroOnce(apps: List<AppRow>) {
        if (settings.heroWasPlaced()) return
        val tally = apps.firstOrNull { it.packageName == systemApps.ownPackage && it.activityName.endsWith(".StatsActivity") } ?: return
        dao.placeFirst(TileRow(tally.key, TileSize.HERO, position = 0))
        settings.setHeroPlaced()
    }

    private companion object {
        val firstStart = listOf(
            SystemRole.PHONE to TileSize.MEDIUM,
            SystemRole.MESSAGES to TileSize.MEDIUM,
            SystemRole.PEOPLE to TileSize.MEDIUM,
            SystemRole.CALENDAR to TileSize.WIDE,
            SystemRole.BROWSER to TileSize.MEDIUM,
            SystemRole.MAIL to TileSize.SMALL,
            SystemRole.CAMERA to TileSize.SMALL,
            SystemRole.CLOCK to TileSize.SMALL,
            SystemRole.SETTINGS to TileSize.SMALL,
            SystemRole.STORE to TileSize.MEDIUM,
            SystemRole.MAPS to TileSize.SMALL,
            SystemRole.CALCULATOR to TileSize.SMALL,
            SystemRole.FILES to TileSize.SMALL,
            SystemRole.PHOTOS to TileSize.WIDE,
            SystemRole.MUSIC to TileSize.MEDIUM,
        )
    }
}
