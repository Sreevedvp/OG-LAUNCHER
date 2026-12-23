package app.oglauncher.core.data.db

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** People keep their Start screen and history when the app updates, from any earlier version. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = instrumentation,
        file = instrumentation.targetContext.getDatabasePath("migration-test.db").also { it.delete() },
        driver = BundledSQLiteDriver(),
        databaseClass = OgDatabase::class,
    )

    @Test
    fun fromVersionOne() = runBlocking {
        helper.createDatabase(1).run {
            fillLauncher()
            close()
        }
        helper.runMigrationsAndValidate(4).run {
            checkLauncher()
            close()
        }
    }

    @Test
    fun fromVersionTwo() = runBlocking {
        helper.createDatabase(2).run {
            fillLauncher()
            execSQL("INSERT INTO usage_session VALUES ('chat', 1000, 61000)")
            execSQL("INSERT INTO `unlock` VALUES (900)")
            execSQL("INSERT INTO ingest_state VALUES ('usage', 61000, 5)")
            close()
        }
        helper.runMigrationsAndValidate(4).run {
            checkLauncher()
            assertEquals(60_000L, number("SELECT SUM(endAt - startAt) FROM usage_session"))
            assertEquals(1L, number("SELECT COUNT(*) FROM `unlock`"))
            assertEquals(61_000L, number("SELECT resumeFrom FROM ingest_state"))
            assertEquals(0L, number("SELECT COUNT(*) FROM lock_session"))
            close()
        }
    }

    @Test
    fun fromVersionThree() = runBlocking {
        helper.createDatabase(3).run {
            fillLauncher()
            close()
        }
        helper.runMigrationsAndValidate(4).run {
            checkLauncher()
            assertEquals(1L, number("SELECT COUNT(*) FROM tile WHERE folder IS NULL"))
            close()
        }
    }

    private fun SQLiteConnection.fillLauncher() {
        execSQL("INSERT INTO app VALUES ('chat/Main', 'chat', 'Main', 'Chat', 0, 1, NULL)")
        execSQL("INSERT INTO tile VALUES ('chat/Main', 'WIDE', 3)")
    }

    private fun SQLiteConnection.checkLauncher() {
        assertEquals(1L, number("SELECT COUNT(*) FROM app WHERE label = 'Chat'"))
        assertEquals(3L, number("SELECT position FROM tile WHERE appKey = 'chat/Main' AND size = 'WIDE'"))
    }

    private fun SQLiteConnection.number(sql: String): Long = prepare(sql).use {
        check(it.step())
        it.getLong(0)
    }
}
