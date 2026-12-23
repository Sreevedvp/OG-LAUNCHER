package app.oglauncher.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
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
    /** Dark tiles with coloured symbols. They light far fewer pixels than filled ones. */
    val darkTiles: Boolean = true,
    val liveTiles: Boolean = true,
    val hideMessageText: Boolean = false,
    val ownNavBar: Boolean = false,
    val island: Boolean = true,
    val photos: Set<String> = emptySet(),
)

class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {
    val settings: Flow<OgSettings> = store.data.map {
        OgSettings(
            accent = it[ACCENT],
            lightTheme = it[LIGHT] ?: false,
            moreTiles = it[MORE_TILES] ?: true,
            softTiles = it[SOFT_TILES] ?: true,
            darkTiles = it[DARK_TILES] ?: true,
            liveTiles = it[LIVE_TILES] ?: true,
            hideMessageText = it[HIDE_TEXT] ?: false,
            ownNavBar = it[OWN_NAV_BAR] ?: false,
            island = it[ISLAND] ?: true,
            photos = it[PHOTOS] ?: emptySet(),
        )
    }

    suspend fun setAccent(name: String) = put { it[ACCENT] = name }
    suspend fun setLightTheme(light: Boolean) = put { it[LIGHT] = light }
    suspend fun setMoreTiles(more: Boolean) = put { it[MORE_TILES] = more }
    suspend fun setSoftTiles(soft: Boolean) = put { it[SOFT_TILES] = soft }
    suspend fun setLiveTiles(live: Boolean) = put { it[LIVE_TILES] = live }
    suspend fun setDarkTiles(dark: Boolean) = put { it[DARK_TILES] = dark }
    suspend fun setHideMessageText(hide: Boolean) = put { it[HIDE_TEXT] = hide }
    suspend fun setOwnNavBar(own: Boolean) = put { it[OWN_NAV_BAR] = own }
    suspend fun setIsland(on: Boolean) = put { it[ISLAND] = on }
    suspend fun setPhotos(uris: Set<String>) = put { it[PHOTOS] = uris }

    internal suspend fun startWasFilled(): Boolean = store.data.first()[START_FILLED] ?: false
    internal suspend fun setStartFilled() = put { it[START_FILLED] = true }
    internal suspend fun heroWasPlaced(): Boolean = store.data.first()[HERO_PLACED] ?: false
    internal suspend fun setHeroPlaced() = put { it[HERO_PLACED] = true }

    private suspend fun put(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit { change(it) }
    }

    private companion object {
        val ACCENT = stringPreferencesKey("accent")
        val LIGHT = booleanPreferencesKey("light_theme")
        val MORE_TILES = booleanPreferencesKey("more_tiles")
        val SOFT_TILES = booleanPreferencesKey("soft_tiles")
        val LIVE_TILES = booleanPreferencesKey("live_tiles")
        val HIDE_TEXT = booleanPreferencesKey("hide_message_text")
        val OWN_NAV_BAR = booleanPreferencesKey("own_nav_bar")
        val ISLAND = booleanPreferencesKey("island")
        val PHOTOS = stringSetPreferencesKey("photos")
        val START_FILLED = booleanPreferencesKey("start_filled")
        val HERO_PLACED = booleanPreferencesKey("hero_placed")
        val DARK_TILES = booleanPreferencesKey("dark_tiles")
    }
}
