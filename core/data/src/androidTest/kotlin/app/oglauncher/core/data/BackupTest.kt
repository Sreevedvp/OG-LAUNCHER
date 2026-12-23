package app.oglauncher.core.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.data.db.FolderRow
import app.oglauncher.core.data.db.IngestState
import app.oglauncher.core.data.db.LimitRow
import app.oglauncher.core.data.db.LockAllowedRow
import app.oglauncher.core.data.db.OgDatabase
import app.oglauncher.core.data.db.TileRow
import app.oglauncher.core.data.db.UnlockRow
import app.oglauncher.core.data.db.UsageSessionRow
import app.oglauncher.core.domain.tiles.TileSize
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val old = Room.inMemoryDatabaseBuilder<OgDatabase>(context).setDriver(BundledSQLiteDriver()).build()
    private val new = Room.inMemoryDatabaseBuilder<OgDatabase>(context).setDriver(BundledSQLiteDriver()).build()

    @After
    fun close() {
        old.close()
        new.close()
    }

    private fun app(name: String) = AppRow("$name/Main", name, "Main", "\"$name\", =1+1", false, 1)

    private suspend fun fill() {
        old.appDao().save(listOf(app("chat"), app("map")))
        old.tileDao().add(listOf(TileRow("chat/Main", TileSize.WIDE, 0), TileRow("map/Main", TileSize.SMALL, 1)))
        old.tileDao().createFolder(FolderRow("folder:1", "Trips ✈"), "map/Main")
        old.usageDao().replaceFrom(0, listOf(UsageSessionRow("chat", 1_000, 61_000)), listOf(UnlockRow(900)), IngestState("usage", 61_000, 5))
        val locks = LockRepository(old.lockDao(), PhoneClock(context))
        locks.start(60_000)
        locks.endEarly()
        old.lockDao().allow(LockAllowedRow("map"))
        old.limitDao().save(LimitRow(packageName = "chat", minutes = 30, days = 127, block = true))
    }

    private suspend fun file() = ByteArrayOutputStream().also { BackupFile.write(it, old.backupDao().read(), mapOf("accent" to "Iris")) }.toByteArray()

    @Test
    fun everythingComesBack() = runBlocking {
        fill()
        val (everything, settings) = BackupFile.read(file().inputStream())
        assertEquals(mapOf("accent" to "Iris"), settings)
        new.appDao().save(listOf(app("chat"), app("map")))
        new.backupDao().replace(everything, now = 9)

        val before = old.backupDao().read()
        val after = new.backupDao().read()
        assertEquals(before.tiles.toSet(), after.tiles.toSet())
        assertEquals(before.folders, after.folders)
        assertEquals(before.sessions, after.sessions)
        assertEquals(before.unlocks, after.unlocks)
        assertEquals(before.state, after.state)
        assertEquals(before.allowed, after.allowed)
        assertEquals(before.limits.map { it.copy(id = 0) }, after.limits.map { it.copy(id = 0) })
        assertEquals(before.locks.map { it.startedAt to it.completed }, after.locks.map { it.startedAt to it.completed })
        assertNull("an installed app stays installed", after.apps.first { it.packageName == "chat" }.removedAt)
    }

    @Test
    fun badFilesAreRefused() = runBlocking {
        fill()
        val good = file().decodeToString()
        val bad = mapOf(
            "empty" to "",
            "a picture" to "\u0089PNG\r\n",
            "another app's file" to "{\"format\":\"other\",\"version\":1}",
            "a newer version" to good.replace("\"version\":1", "\"version\":2"),
            "cut off" to good.dropLast(good.length / 2),
            "a wrong size" to good.replace("WIDE", "HUGE"),
            "a visit that ends before it starts" to good.replace("[\"chat\",1000,61000]", "[\"chat\",61000,1000]"),
            "a missing folder" to good.replace("[[\"folder:1\",\"Trips ✈\"]]", "[]"),
        )
        bad.forEach { (name, text) ->
            assertTrue("$name was accepted", runCatching { BackupFile.read(text.byteInputStream()) }.exceptionOrNull() is NotABackup)
        }
    }

    @Test
    fun spreadsheetCellsCannotRunFormulas() = runBlocking {
        old.appDao().save(listOf(app("chat").copy(label = "=HYPERLINK(\"x\")")))
        old.usageDao().replaceFrom(0, listOf(UsageSessionRow("chat", 1_000, 61_000)), emptyList(), IngestState("usage", 61_000, 5))
        val csv = ByteArrayOutputStream().also { BackupFile.writeCsv(it, old.backupDao().read()) }.toString()
        assertTrue(csv, csv.lines()[1].startsWith("\"'=HYPERLINK(\"\"x\"\")\",chat,"))
        assertTrue(csv, csv.lines()[1].endsWith(",60"))
    }

    @Test
    fun foldersOpenAndClose() = runBlocking {
        fill()
        val tiles = old.tileDao()
        tiles.putInFolder("chat/Main", "folder:1")
        assertEquals(2, tiles.observe().first().count { it.folder == "folder:1" })
        tiles.takeOut("chat/Main", "folder:1")
        assertEquals(1, tiles.observeFolders().first().size)
        tiles.takeOut("map/Main", "folder:1")
        assertTrue("an empty folder goes away", tiles.observeFolders().first().isEmpty())
        assertEquals(setOf("chat/Main", "map/Main"), tiles.observe().first().mapTo(HashSet()) { it.appKey })
    }
}
