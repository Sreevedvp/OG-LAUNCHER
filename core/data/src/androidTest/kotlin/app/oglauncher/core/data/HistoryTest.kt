package app.oglauncher.core.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.oglauncher.core.data.db.IngestState
import app.oglauncher.core.data.db.OgDatabase
import app.oglauncher.core.data.db.UnlockRow
import app.oglauncher.core.data.db.UsageSessionRow
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder<OgDatabase>(context).setDriver(BundledSQLiteDriver()).build()
    private val dao = database.usageDao()
    private val usage = UsageRepository(dao, database.appDao(), UsageReader(context))
    private val locks = LockRepository(database.lockDao(), PhoneClock(context))
    private val today = LocalDate.now()
    private val day = 24 * 60 * 60_000L

    @After
    fun close() = database.close()

    private fun startOf(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private suspend fun fill() {
        val now = startOf(today)
        val starts = listOf(now - 100 * day, now - 10 * day)
        dao.replaceFrom(0, starts.map { UsageSessionRow("a", it, it + 1_000) }, starts.map(::UnlockRow), IngestState("usage", now, now))
    }

    @Test
    fun pruningKeepsWhatIsNewEnough() = runBlocking {
        fill()
        usage.prune(today.minusMonths(1))
        assertEquals(1, dao.sessions(0, Long.MAX_VALUE).first().size)
        assertEquals(1, dao.unlocks(0, Long.MAX_VALUE).first().size)
    }

    @Test
    fun deletingLeavesNothingButARunningLock() = runBlocking {
        fill()
        locks.start(60_000)
        locks.endEarly()
        locks.start(25 * 60_000L)
        usage.forgetAll(now = 5)
        assertTrue(dao.sessions(0, Long.MAX_VALUE).first().isEmpty())
        assertTrue(dao.unlocks(0, Long.MAX_VALUE).first().isEmpty())
        assertTrue(locks.past.first().isEmpty())
        assertNotNull(locks.running.first())
        assertEquals("older data must not come back", 5L, dao.state()?.resumeFrom)
    }

    @Test
    fun aDamagedDatabaseIsRecognisedAndSetAside() = runBlocking {
        val file = context.getDatabasePath(DataCare.DATABASE)
        file.parentFile?.mkdirs()
        file.writeText("this is no database ".repeat(500))
        val broken = Room.databaseBuilder<OgDatabase>(context, DataCare.DATABASE).setDriver(BundledSQLiteDriver()).build()
        val error = runCatching { broken.usageDao().state() }.exceptionOrNull()
        broken.close()
        assertTrue("not recognised: $error", error != null && DataCare.isDamage(error))

        assertFalse(DataCare.prepare(context))
        DataCare.askForFreshStart(context)
        assertTrue(DataCare.prepare(context))
        assertFalse(file.exists())
        assertTrue(File(file.path + ".damaged").exists())
        DataCare.deleteCopy(context)
        assertFalse(File(file.path + ".damaged").exists())
        assertFalse("only once", DataCare.prepare(context))
    }
}
