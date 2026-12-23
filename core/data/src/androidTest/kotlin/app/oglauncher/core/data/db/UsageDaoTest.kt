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
class UsageDaoTest {
    private val database = Room.inMemoryDatabaseBuilder<OgDatabase>(
        InstrumentationRegistry.getInstrumentation().targetContext,
    ).setDriver(BundledSQLiteDriver()).build()
    private val usage = database.usageDao()

    @After
    fun close() = database.close()

    @Test
    fun repeatingAnImportChangesNothing() = runBlocking {
        repeat(3) {
            usage.replaceFrom(
                from = 100,
                sessions = listOf(UsageSessionRow("a", 100, 200), UsageSessionRow("b", 200, 300)),
                unlocks = listOf(UnlockRow(90)),
                state = IngestState("usage", 300, 1),
            )
        }
        assertEquals(listOf("a", "b"), usage.sessions(0, 1_000).first().map { it.packageName })
        assertEquals(listOf(90L), usage.unlocks(0, 1_000).first())
        assertEquals(300L, usage.state()?.resumeFrom)
        // Only visits that touch the asked-for time come back.
        assertEquals(listOf("b"), usage.sessions(200, 1_000).first().map { it.packageName })
    }

    @Test
    fun newOrderIsKept() = runBlocking {
        val tiles = database.tileDao()
        database.appDao().sync(listOf("a", "b", "c").map { AppRow(it, it, it, it, false, 0) }, 1)
        listOf("a", "b", "c").forEach { tiles.pin(it, TileSize.SMALL) }
        tiles.reorder(listOf("c", "a", "b"))
        assertEquals(listOf("c", "a", "b"), tiles.observe().first().map { it.appKey })
    }
}
