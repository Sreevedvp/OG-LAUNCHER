package app.oglauncher.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class OgSettings(
    val accent: String? = null,
    val lightTheme: Boolean = false,
    /** Six columns, as on large Lumias. Off gives the classic four. */
    val moreTiles: Boolean = true,
    /** Our own look. Off gives plain square tiles. */
    val softTiles: Boolean = true,
    /** Name of a block style; null means the default. */
    val tileStyle: String? = null,
    val liveTiles: Boolean = true,
    val hideMessageText: Boolean = true,
    val ownNavBar: Boolean = false,
    val island: Boolean = true,
    val weeklyReview: Boolean = true,
    /** While locked, the phone is a music player. */
    val lockPlayer: Boolean = false,
    /** Months of history to keep. Zero keeps everything. */
    val keepMonths: Int = 0,
    val photos: Set<String> = emptySet(),
)

class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {
    val settings: Flow<OgSettings> = store.data.map {
        OgSettings(
            accent = it[ACCENT],
            lightTheme = it[LIGHT] ?: false,
            moreTiles = it[MORE_TILES] ?: true,
            softTiles = it[SOFT_TILES] ?: true,
            tileStyle = it[TILE_STYLE],
            liveTiles = it[LIVE_TILES] ?: true,
            hideMessageText = it[HIDE_TEXT] ?: true,
            ownNavBar = it[OWN_NAV_BAR] ?: false,
            island = it[ISLAND] ?: true,
            weeklyReview = it[WEEKLY] ?: true,
            lockPlayer = it[LOCK_PLAYER] ?: false,
            keepMonths = it[KEEP_MONTHS] ?: 0,
            photos = it[PHOTOS] ?: emptySet(),
        )
    }

    suspend fun setAccent(name: String) = put { it[ACCENT] = name }
    suspend fun setLightTheme(light: Boolean) = put { it[LIGHT] = light }
    suspend fun setMoreTiles(more: Boolean) = put { it[MORE_TILES] = more }
    suspend fun setSoftTiles(soft: Boolean) = put { it[SOFT_TILES] = soft }
    suspend fun setLiveTiles(live: Boolean) = put { it[LIVE_TILES] = live }
    suspend fun setTileStyle(style: String) = put { it[TILE_STYLE] = style }
    suspend fun setHideMessageText(hide: Boolean) = put { it[HIDE_TEXT] = hide }
    suspend fun setOwnNavBar(own: Boolean) = put { it[OWN_NAV_BAR] = own }
    suspend fun setIsland(on: Boolean) = put { it[ISLAND] = on }
    suspend fun setPhotos(uris: Set<String>) = put { it[PHOTOS] = uris }
    suspend fun setWeeklyReview(on: Boolean) = put { it[WEEKLY] = on }
    suspend fun setKeepMonths(months: Int) = put { it[KEEP_MONTHS] = months }
    suspend fun setLockPlayer(on: Boolean) = put { it[LOCK_PLAYER] = on }

    /** Choices that make sense on another phone. Photos stay behind: their permission does not travel. */
    internal suspend fun portable(): Map<String, String> = store.data.first().let { all -> portable.mapNotNull { key -> all[key]?.let { key.name to it.toString() } }.toMap() }

    internal suspend fun restore(values: Map<String, String>) = put { all ->
        values[ACCENT.name]?.let { all[ACCENT] = it }
        values[TILE_STYLE.name]?.let { all[TILE_STYLE] = it }
        values[KEEP_MONTHS.name]?.toIntOrNull()?.let { all[KEEP_MONTHS] = it }
        switches.forEach { key -> values[key.name]?.toBooleanStrictOrNull()?.let { all[key] = it } }
        // The restored tiles are the ones to keep.
        all[START_FILLED] = true
        all[HERO_PLACED] = true
    }

    /** The Monday of the last weekly review that was sent. */
    suspend fun weeklySent(): LocalDate? = store.data.first()[WEEKLY_SENT]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    suspend fun setWeeklySent(monday: LocalDate) = put { it[WEEKLY_SENT] = monday.toString() }

    internal suspend fun startWasFilled(): Boolean = store.data.first()[START_FILLED] ?: false
    internal suspend fun setStartFilled() = put { it[START_FILLED] = true }
    internal suspend fun heroWasPlaced(): Boolean = store.data.first()[HERO_PLACED] ?: false
    internal suspend fun setHeroPlaced() = put { it[HERO_PLACED] = true }

    private suspend fun put(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit { change(it) }
    }

    internal companion object {
        fun forgetStart(preferences: androidx.datastore.preferences.core.MutablePreferences) {
            preferences.remove(START_FILLED)
            preferences.remove(HERO_PLACED)
        }

        private val ACCENT = stringPreferencesKey("accent")
        private val LIGHT = booleanPreferencesKey("light_theme")
        private val MORE_TILES = booleanPreferencesKey("more_tiles")
        private val SOFT_TILES = booleanPreferencesKey("soft_tiles")
        private val LIVE_TILES = booleanPreferencesKey("live_tiles")
        private val HIDE_TEXT = booleanPreferencesKey("hide_message_text")
        private val OWN_NAV_BAR = booleanPreferencesKey("own_nav_bar")
        private val ISLAND = booleanPreferencesKey("island")
        private val PHOTOS = stringSetPreferencesKey("photos")
        private val START_FILLED = booleanPreferencesKey("start_filled")
        private val HERO_PLACED = booleanPreferencesKey("hero_placed")
        private val TILE_STYLE = stringPreferencesKey("tile_style")
        private val WEEKLY = booleanPreferencesKey("weekly_review")
        private val KEEP_MONTHS = intPreferencesKey("keep_months")
        private val LOCK_PLAYER = booleanPreferencesKey("lock_player")
        private val switches = listOf(LIGHT, MORE_TILES, SOFT_TILES, LIVE_TILES, HIDE_TEXT, OWN_NAV_BAR, ISLAND, WEEKLY, LOCK_PLAYER)
        private val portable: List<Preferences.Key<*>> = switches + listOf(ACCENT, TILE_STYLE, KEEP_MONTHS)
        private val WEEKLY_SENT = stringPreferencesKey("weekly_sent")
    }
}
