package app.oglauncher.home.art

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import app.oglauncher.core.design.Og


/** Draws the app's symbol centred in the available space. [symbol] is the symbol's longest side. */
@Composable
fun AppSymbol(art: AppArt?, symbol: Dp, modifier: Modifier = Modifier, fillsTile: Boolean = true) {
    val tint = ColorFilter.tint(Og.colors.symbol(art?.color))
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (art) {
            // Our symbols carry a small margin inside their own square.
            is AppArt.Symbol -> Image(painterResource(art.id), null, Modifier.size(symbol * 1.18f), colorFilter = tint)
            is AppArt.Glyph -> Image(
                art.image, null, Modifier.size(symbol),
                contentScale = ContentScale.Fit, colorFilter = tint, filterQuality = FilterQuality.High,
            )
            is AppArt.Picture -> Image(
                art.image, null, Modifier.fillMaxSize(),
                contentScale = if (fillsTile) ContentScale.Crop else ContentScale.Fit, filterQuality = FilterQuality.High,
            )
            is AppArt.Icon -> Image(art.image, null, Modifier.size(symbol * 1.2f), filterQuality = FilterQuality.High)
            null -> Unit
        }
    }
}
