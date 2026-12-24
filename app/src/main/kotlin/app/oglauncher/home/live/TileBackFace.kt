package app.oglauncher.home.live

import android.app.AlarmManager
import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.design.Og
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.home.R
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** @param running false while Start is hidden, so nothing animates or ticks unseen. */
@Composable
fun TileBackFace(back: TileBack, label: Float, inset: Float, running: Boolean) {
    when (back) {
        is TileBack.Message -> Texts(back.title, back.text, label, inset)
        is TileBack.Music -> {
            back.playing.cover?.let { Cover(it) }
            Column(Modifier.fillMaxSize().padding(Og.wp(inset)), Arrangement.Bottom) {
                if (!back.playing.isPlaying) Line(stringResource(R.string.last_played), label * 0.78f, FontWeight.Normal, Color.White.copy(alpha = 0.75f))
                Line(back.playing.title, label, FontWeight.SemiBold, Color.White)
                Line(back.playing.artist, label * 0.85f, FontWeight.Normal, Color.White)
            }
        }
        TileBack.Clock -> {
            val context = LocalContext.current
            val now = rememberMinute(running)
            val time = remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) }
            Big(time.substringBefore(' '), remember(now) { nextAlarm(context) } ?: stringResource(R.string.no_alarm), label, inset)
        }
        is TileBack.Battery -> Big("${back.percent}%", stringResource(if (back.charging) R.string.charging else R.string.battery), label, inset)
        is TileBack.ScreenTime -> Big(
            UsageSummary.duration(back.today.millis),
            pluralStringResource(R.plurals.unlocks_today, back.today.unlocks, back.today.unlocks),
            label, inset,
        )
        is TileBack.Photos -> Photos(back.uris)
    }
}

@Composable
private fun Texts(title: String, text: String, label: Float, inset: Float) {
    Column(Modifier.fillMaxSize().padding(Og.wp(inset))) {
        if (title.isNotBlank()) Line(title, label, FontWeight.SemiBold)
        BasicText(text, style = Og.text(label * 0.92f, FontWeight.Normal, Og.colors.onTile), overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Big(value: String, caption: String, label: Float, inset: Float) {
    Column(Modifier.fillMaxSize().padding(Og.wp(inset)), Arrangement.Bottom) {
        BasicText(value, style = Og.text(if (value.length > 5) 32f else 42f, FontWeight.Light, Og.colors.symbol(null)), maxLines = 1, softWrap = false)
        Line(caption, label * 0.88f, FontWeight.Normal)
    }
}

@Composable
private fun Line(text: String, size: Float, weight: FontWeight, color: Color = Og.colors.onTile) =
    BasicText(text, style = Og.text(size, weight, color), maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Cover(image: ImageBitmap) {
    Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Shade()
}

/** Keeps white text readable on any picture. */
@Composable
private fun Shade() = Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))

/** One of the chosen pictures, a different one each time the tile turns. Nothing moves, so nothing is redrawn. */
@Composable
private fun Photos(uris: List<String>) {
    val context = LocalContext.current
    val uri = remember(uris) { uris.random() }
    val picture by produceState<ImageBitmap?>(null, uri) { value = loadPhoto(context, uri) }
    picture?.let { Cover(it) }
}

private suspend fun loadPhoto(context: Context, uri: String): ImageBitmap? = withContext(Dispatchers.IO) {
    // The photo may have been deleted since it was chosen.
    runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))) { decoder, info, _ ->
            val shrink = (maxOf(info.size.width, info.size.height) / 900).coerceAtLeast(1)
            decoder.setTargetSampleSize(shrink)
        }.asImageBitmap()
    }.getOrNull()
}

@Composable
private fun rememberMinute(running: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (running) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    return now
}

private fun nextAlarm(context: Context): String? =
    context.getSystemService(AlarmManager::class.java).nextAlarmClock?.let {
        val day = DateFormat.format("EEE", it.triggerTime)
        "$day ${DateFormat.getTimeFormat(context).format(Date(it.triggerTime))}"
    }
