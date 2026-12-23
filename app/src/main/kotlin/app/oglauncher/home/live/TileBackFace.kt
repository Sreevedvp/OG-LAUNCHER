package app.oglauncher.home.live

import android.app.AlarmManager
import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.design.MotionSpec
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
                Line(back.playing.title, label, FontWeight.SemiBold)
                Line(back.playing.artist, label * 0.85f, FontWeight.Normal)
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
        is TileBack.Photos -> Photos(back.uris, running)
    }
}

@Composable
private fun Texts(title: String, text: String, label: Float, inset: Float) {
    Column(Modifier.fillMaxSize().padding(Og.wp(inset))) {
        if (title.isNotBlank()) Line(title, label, FontWeight.SemiBold)
        BasicText(text, style = Og.text(label * 0.92f, FontWeight.Normal, Color.White), overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Big(value: String, caption: String, label: Float, inset: Float) {
    Column(Modifier.fillMaxSize().padding(Og.wp(inset)), Arrangement.Bottom) {
        BasicText(value, style = Og.text(if (value.length > 5) 32f else 42f, FontWeight.Light, Color.White), maxLines = 1, softWrap = false)
        Line(caption, label * 0.88f, FontWeight.Normal)
    }
}

@Composable
private fun Line(text: String, size: Float, weight: FontWeight) =
    BasicText(text, style = Og.text(size, weight, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Cover(image: ImageBitmap) {
    Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Shade()
}

/** Keeps white text readable on any picture. */
@Composable
private fun Shade() = Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))

/** Chosen pictures, one after another, each drifting slowly upwards. */
@Composable
private fun Photos(uris: List<String>, running: Boolean) {
    val context = LocalContext.current
    var index by remember(uris) { mutableIntStateOf(0) }
    LaunchedEffect(uris, running) {
        while (running && uris.size > 1) {
            delay(MotionSpec.PHOTO_MS.toLong())
            index = (index + 1) % uris.size
        }
    }
    val picture by produceState<ImageBitmap?>(null, uris, index) { value = loadPhoto(context, uris[index]) ?: value }
    val drift = if (running) {
        rememberInfiniteTransition(label = "drift").animateFloat(
            -1f, 1f, infiniteRepeatable(tween(MotionSpec.PHOTO_MS, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
        ).value
    } else {
        0f
    }
    Box(Modifier.fillMaxSize()) {
        picture?.let {
            Image(
                it, null,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.12f
                    scaleY = 1.12f
                    translationY = drift * size.height * 0.05f
                },
                contentScale = ContentScale.Crop,
            )
        }
        Shade()
    }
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
