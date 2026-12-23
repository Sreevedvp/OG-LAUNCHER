package app.oglauncher.core.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.oglauncher.core.data.db.LockRow
import app.oglauncher.core.data.db.OgDatabase
import app.oglauncher.core.data.db.SavedClocks
import app.oglauncher.core.domain.lock.LockTimer
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusRepositoriesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder<OgDatabase>(context).setDriver(BundledSQLiteDriver()).build()
    private val clock = PhoneClock(context)
    private val locks = LockRepository(database.lockDao(), clock)
    private val limits = LimitRepository(database.limitDao(), UsageRepository(database.usageDao(), database.appDao(), UsageReader(context)))

    @After
    fun close() = database.close()

    @Test
    fun aLockRunsAndCanBeEndedEarly() = runBlocking {
        locks.setAllowed("music", true)
        locks.start(25 * 60_000L)
        val lock = checkNotNull(locks.running.first())
        assertEquals(setOf("music"), lock.allowed)
        assertTrue(lock.timer.remaining <= 25 * 60_000L)

        locks.askToExit()
        assertNotNull(locks.running.first()?.exitAsked)
        locks.stay()
        assertNull(locks.running.first()?.exitAsked)

        locks.endEarly()
        assertNull(locks.running.first())
        assertEquals(0, locks.summary.first().completed)
    }

    @Test
    fun aLockThatRanOutWhileThePhoneWasOffIsCompleted() = runBlocking {
        val now = clock.now()
        val hourAgo = SavedClocks(now.wall - 60 * 60_000, 5_000, now.boot - 1)
        database.lockDao().save(LockRow(startedAt = hourAgo.wall, durationMs = 30 * 60_000, remainingMs = 30 * 60_000, saved = hourAgo))
        assertNull(locks.running.first())
        assertTrue(locks.checkpoint())
        assertEquals(1, locks.summary.first().completed)
        assertFalse("a lock ends only once", locks.checkpoint())
    }

    @Test
    fun damagedDataNeverLocksAnyone() = runBlocking {
        val now = clock.now()
        listOf(LockTimer.MAX_MS * 50, -1L, 0L).forEach { nonsense ->
            database.lockDao().save(LockRow(startedAt = 1, durationMs = nonsense, remainingMs = nonsense, saved = SavedClocks(now.wall, now.elapsed, now.boot)))
            assertNull("$nonsense", locks.running.first())
            assertFalse(locks.checkpoint())
            assertNull(database.lockDao().running())
        }
    }

    @Test
    fun startingAgainReplacesTheOldLock() = runBlocking {
        locks.start(60 * 60_000L)
        locks.start(10 * 60_000L)
        assertEquals(10 * 60_000L, locks.running.first()?.durationMs)
        locks.endEarly()
        assertNull(locks.running.first())
    }

    @Test
    fun oneLimitPerAppAndNewsOnlyOnce() = runBlocking {
        val all = DayOfWeek.entries.toSet()
        limits.save("chat", 30, all, block = false)
        limits.save("chat", 45, setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), block = true)
        limits.save(null, 180, all, block = false)
        val rules = limits.rules.first()
        assertEquals(2, rules.size)
        val chat = rules.single { it.packageName == "chat" }
        assertEquals(45 to setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), chat.minutes to chat.days)
        assertNotNull(rules.single { it.packageName == null })

        assertTrue(limits.isNews(chat.id, LimitNews.WARNED))
        assertFalse(limits.isNews(chat.id, LimitNews.WARNED))
        assertTrue(limits.isNews(chat.id, LimitNews.REACHED))

        repeat(5) { limits.snooze(chat.id) }
        assertEquals(0, limits.snoozesLeft(chat.id))
    }

    /** Checked on every Android version we test: without this, a lock could cut off calls. */
    @Test
    fun thePhoneAppAndSettingsAreFoundOnThisDevice() {
        val system = SystemApps(context)
        assertTrue(system.callsAreSafe())
        val always = system.alwaysAllowed()
        assertTrue(always.toString(), system.packageFor(SystemRole.SETTINGS) in always)
        system.packageFor(SystemRole.PHONE)?.let { assertTrue(it in always) }
    }
}
