package app.oglauncher.core.data

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.data.db.Everything
import app.oglauncher.core.data.db.FolderRow
import app.oglauncher.core.data.db.IngestState
import app.oglauncher.core.data.db.LimitRow
import app.oglauncher.core.data.db.LockAllowedRow
import app.oglauncher.core.data.db.LockRow
import app.oglauncher.core.data.db.SavedClocks
import app.oglauncher.core.data.db.TileRow
import app.oglauncher.core.data.db.UnlockRow
import app.oglauncher.core.data.db.UsageSessionRow
import app.oglauncher.core.data.db.WidgetKey
import app.oglauncher.core.domain.tiles.TileSize
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class NotABackup(message: String) : IOException(message)

/**
 * The backup file: JSON, with every table as a list of rows and every row as a list of values. Reading
 * checks the whole file before anything on the phone is changed.
 */
internal object BackupFile {
    private const val FORMAT = "og-launcher-backup"
    private const val VERSION = 1
    private const val MOST_ROWS = 5_000_000

    fun write(out: OutputStream, all: Everything, settings: Map<String, String>) {
        val json = JsonWriter(out.bufferedWriter())
        fun <T> table(name: String, rows: List<T>, values: (T) -> List<Any?>) {
            json.name(name).beginArray()
            rows.forEach { row ->
                json.beginArray()
                values(row).forEach { value ->
                    when (value) {
                        null -> json.nullValue()
                        is Number -> json.value(value)
                        is Boolean -> json.value(value)
                        else -> json.value(value.toString())
                    }
                }
                json.endArray()
            }
            json.endArray()
        }
        json.beginObject()
        json.name("format").value(FORMAT)
        json.name("version").value(VERSION)
        table("settings", settings.toList()) { listOf(it.first, it.second) }
        table("app", all.apps) { listOf(it.key, it.packageName, it.activityName, it.label, it.isSystem, it.installedAt, it.removedAt) }
        table("tile", all.tiles.filter { WidgetKey.idOf(it.appKey) == null }) { listOf(it.appKey, it.size, it.position, it.folder) }
        table("folder", all.folders) { listOf(it.key, it.name) }
        table("session", all.sessions) { listOf(it.packageName, it.startAt, it.endAt) }
        table("unlock", all.unlocks) { listOf(it.at) }
        table("state", listOfNotNull(all.state)) { listOf(it.resumeFrom, it.firstRunAt) }
        table("lock", all.locks) { listOf(it.startedAt, it.durationMs, it.endedAt, it.completed, it.attempts) }
        table("allowed", all.allowed) { listOf(it.packageName) }
        table("limit", all.limits) { listOf(it.packageName, it.minutes, it.days, it.block) }
        json.endObject()
        json.flush()
    }

    fun read(input: InputStream): Pair<Everything, Map<String, String>> = try {
        val json = JsonReader(input.bufferedReader())
        val tables = HashMap<String, List<List<String?>>>()
        var format: String? = null
        var version = 0
        json.beginObject()
        while (json.hasNext()) {
            when (val name = json.nextName()) {
                "format" -> format = json.nextString()
                "version" -> version = json.nextInt()
                else -> tables[name] = rows(json)
            }
        }
        json.endObject()
        if (format != FORMAT) throw NotABackup("not an OG Launcher backup")
        if (version !in 1..VERSION) throw NotABackup("made by a newer version")
        build(tables)
    } catch (e: NotABackup) {
        throw e
    } catch (e: IOException) {
        throw NotABackup(e.message.orEmpty())
    } catch (e: RuntimeException) {
        // Wrong types, missing values, unknown sizes: the file is not what it says.
        throw NotABackup(e.toString())
    }

    private fun rows(json: JsonReader): List<List<String?>> = buildList {
        json.beginArray()
        while (json.hasNext()) {
            if (size >= MOST_ROWS) throw NotABackup("too large")
            add(
                buildList {
                    json.beginArray()
                    while (json.hasNext()) {
                        when (json.peek()) {
                            JsonToken.NULL -> { json.nextNull(); add(null) }
                            JsonToken.BOOLEAN -> add(json.nextBoolean().toString())
                            else -> add(json.nextString())
                        }
                    }
                    json.endArray()
                },
            )
        }
        json.endArray()
    }

    private fun build(tables: Map<String, List<List<String?>>>): Pair<Everything, Map<String, String>> {
        fun <T> table(name: String, make: (List<String?>) -> T) = tables[name].orEmpty().map(make)
        fun List<String?>.text(index: Int) = requireNotNull(this[index])
        fun List<String?>.long(index: Int) = text(index).toLong()
        fun List<String?>.flag(index: Int) = text(index).toBooleanStrict()

        val everything = Everything(
            apps = table("app") { AppRow(it.text(0), it.text(1), it.text(2), it.text(3), it.flag(4), it.long(5), it[6]?.toLong()) },
            tiles = table("tile") { TileRow(it.text(0), TileSize.valueOf(it.text(1)), it.text(2).toInt(), it[3]) },
            folders = table("folder") { FolderRow(it.text(0), it.text(1)) },
            sessions = table("session") { UsageSessionRow(it.text(0), it.long(1), it.long(2)) },
            unlocks = table("unlock") { UnlockRow(it.long(0)) },
            state = table("state") { IngestState("usage", it.long(0), it.long(1)) }.firstOrNull(),
            locks = table("lock") {
                LockRow(startedAt = it.long(0), durationMs = it.long(1), remainingMs = 0, saved = SavedClocks(0, 0, 0), endedAt = it.long(2), completed = it.flag(3), attempts = it.text(4).toInt())
            },
            allowed = table("allowed") { LockAllowedRow(it.text(0)) },
            limits = table("limit") { LimitRow(packageName = it.text(0), minutes = it.text(1).toInt(), days = it.text(2).toInt(), block = it.flag(3)) },
        )
        val folders = everything.folders.mapTo(HashSet()) { it.key }
        require(everything.sessions.all { it.endAt >= it.startAt }) { "a visit ends before it starts" }
        require(everything.tiles.all { it.folder == null || it.folder in folders }) { "a folder is missing" }
        require(everything.limits.all { it.minutes in 1..24 * 60 }) { "a limit is out of range" }
        return everything to table("settings") { it.text(0) to it.text(1) }.toMap()
    }

    /** One line per visit, for spreadsheets. */
    fun writeCsv(out: OutputStream, all: Everything) {
        val names = all.apps.associate { it.packageName to it.label }
        val time = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(java.time.ZoneId.systemDefault())
        // A cell starting with = + - or @ would run as a formula.
        fun cell(text: String) = "\"" + (if (text.firstOrNull() in setOf('=', '+', '-', '@')) "'$text" else text).replace("\"", "\"\"") + "\""
        out.bufferedWriter().apply {
            write("app,package,start,end,seconds\r\n")
            all.sessions.forEach {
                write("${cell(names[it.packageName] ?: it.packageName)},${it.packageName},${time.format(java.time.Instant.ofEpochMilli(it.startAt))},${time.format(java.time.Instant.ofEpochMilli(it.endAt))},${(it.endAt - it.startAt) / 1000}\r\n")
            }
            flush()
        }
    }
}
