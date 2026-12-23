package app.oglauncher.core.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OgDatabaseTest {
    private val database = Room.inMemoryDatabaseBuilder<OgDatabase>(
        InstrumentationRegistry.getInstrumentation().targetContext,
    ).setDriver(BundledSQLiteDriver()).build()

    @After
    fun close() = database.close()

    @Test
    fun savingTwiceKeepsTheLatestRow() = runBlocking {
        val dao = database.ingestStateDao()
        dao.save(IngestState("usage", lastEventAt = 1, lastRunAt = 2))
        dao.save(IngestState("usage", lastEventAt = 3, lastRunAt = 4, lastError = "late"))

        assertEquals(IngestState("usage", 3, 4, "late"), dao.observe("usage").first())
        assertNull(dao.observe("other").first())
    }
}
