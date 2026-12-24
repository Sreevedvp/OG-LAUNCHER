package app.oglauncher.home.live

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONObject

/** The last song of each music app, so its tile has something to show after a restart. One song per app, no list. */
@Singleton
class LastPlayed @Inject constructor(@ApplicationContext context: Context) {
    private val folder = File(context.noBackupFilesDir, "music")

    @Synchronized
    fun load(): Map<String, NowPlaying> = folder.listFiles { file -> file.extension == "json" }.orEmpty().mapNotNull { file ->
        runCatching {
            val json = JSONObject(file.readText())
            val name = json.getString("package")
            val cover = BitmapFactory.decodeFile(File(folder, "$name.jpg").path)?.asImageBitmap()
            name to NowPlaying(name, json.getString("title"), json.getString("artist"), cover, isPlaying = false)
        }.getOrNull()
    }.toMap()

    @Synchronized
    fun save(song: NowPlaying) {
        runCatching {
            folder.mkdirs()
            write("${song.packageName}.json") { it.write(JSONObject().put("package", song.packageName).put("title", song.title).put("artist", song.artist).toString().toByteArray()) }
            val cover = song.cover
            if (cover == null) File(folder, "${song.packageName}.jpg").delete() else write("${song.packageName}.jpg") { cover.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 88, it) }
        }
    }

    @Synchronized
    fun clear() {
        folder.deleteRecursively()
    }

    private fun write(name: String, content: (java.io.OutputStream) -> Unit) {
        val file = AtomicFile(File(folder, name))
        val out = file.startWrite()
        try {
            content(out)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }
}
