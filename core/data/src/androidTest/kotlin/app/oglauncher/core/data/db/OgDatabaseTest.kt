package app.oglauncher.core.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.oglauncher.core.domain.tiles.TileSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OgDatabaseTest {
    private val database = Room.inMemoryDatabaseBuilder<OgDatabase>(
        InstrumentationRegistry.getInstrumentation().targetContext,
    ).setDriver(BundledSQLiteDriver()).build()
    private val apps = database.appDao()
    private val tiles = database.tileDao()

    @After
    fun close() = database.close()

    @Test
    fun removedAppLosesItsTileUntilItReturns() = runBlocking {
        apps.sync(listOf(app("a"), app("b")), now = 1)
        tiles.pin("a", TileSize.MEDIUM)
        tiles.pin("b", TileSize.SMALL)
        assertEquals(listOf("a", "b"), pinned())

        apps.sync(listOf(app("b")), now = 2)
        assertEquals(listOf("b"), apps.observeInstalled().first().map { it.key })
        assertEquals(listOf("b"), pinned())

        apps.sync(listOf(app("a"), app("b")), now = 3)
        assertEquals(listOf("a", "b"), pinned())
    }

    @Test
    fun pinningTwiceKeepsOneTile() = runBlocking {
        apps.sync(listOf(app("a")), now = 1)
        tiles.pin("a", TileSize.MEDIUM)
        tiles.resize("a", TileSize.WIDE)
        tiles.pin("a", TileSize.MEDIUM)
        assertEquals(listOf(TileSize.WIDE), tiles.observe().first().map { it.size })
        tiles.unpin("a")
        assertEquals(emptyList<String>(), pinned())
    }

    private suspend fun pinned() = tiles.observe().first().map { it.appKey }

    private fun app(key: String) = AppRow(key, key, key, key, isSystem = false, installedAt = 0)
}
