package app.oglauncher.home.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Og
import app.oglauncher.core.domain.usage.DayUsage
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.core.domain.usage.by
import app.oglauncher.home.R
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.rememberAppArt
import java.time.LocalTime
import kotlin.math.abs

/**
 * The day at a glance, across the whole width of Start: total, comparison, hours and top apps.
 * It changes only when new usage arrives. Nothing in it animates.
 */
@Composable
fun TallyHero(tally: Tally?, appFor: (String) -> AppRow?) {
    Column(Modifier.fillMaxSize().padding(horizontal = Og.wp(18), vertical = Og.wp(14))) {
        if (tally == null) return@Column Invitation()
        val today = tally.today
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Column {
                Text(stringResource(R.string.stats_label), 17f, Og.colors.onTileSubtle, FontWeight.SemiBold)
                Text(UsageSummary.duration(today.millis), 68f, Og.colors.symbol(null), FontWeight.Light)
            }
            Column(Modifier.padding(top = Og.wp(2)), horizontalAlignment = Alignment.End) {
                Text(pluralStringResource(R.plurals.unlocks_today, today.unlocks, today.unlocks), 17f, Og.colors.onTileSubtle)
                tally.yesterday?.let { Text(comparison(today, it), 17f, Og.colors.onTile) }
            }
        }
        Hours(today, Modifier.weight(1f).fillMaxWidth().padding(vertical = Og.wp(10)))
        if (today.apps.isEmpty()) {
            Text(stringResource(R.string.nothing_yet), 18f, Og.colors.onTileSubtle)
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Og.wp(10))) {
                repeat(TOP_APPS) { index ->
                    val usage = today.apps.getOrNull(index)
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        if (usage != null) {
                            val app = appFor(usage.packageName)
                            Box(Modifier.size(Og.wp(30))) { app?.let { AppSymbol(rememberAppArt(it), Og.wp(24)) } }
                            Column(Modifier.padding(start = Og.wp(8))) {
                                Text(app?.label ?: usage.packageName, 16f, Og.colors.onTile, FontWeight.SemiBold)
                                Text(UsageSummary.duration(usage.millis), 15f, Og.colors.onTileSubtle)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val TOP_APPS = 3

@Composable
private fun comparison(today: DayUsage, yesterday: DayUsage): String {
    val now = LocalTime.now()
    val difference = today.millis - yesterday.by(now.hour, now.minute)
    val amount = UsageSummary.duration(abs(difference))
    return when {
        abs(difference) < 60_000 -> stringResource(R.string.same_as_yesterday)
        difference < 0 -> stringResource(R.string.less_than_yesterday, amount)
        else -> stringResource(R.string.more_than_yesterday, amount)
    }
}

@Composable
private fun Hours(day: DayUsage, modifier: Modifier) {
    val top = day.hours.max().coerceAtLeast(1)
    val now = LocalTime.now().hour
    val shape = RoundedCornerShape(topStart = Og.wp(3), topEnd = Og.wp(3))
    Row(modifier, Arrangement.spacedBy(Og.wp(5)), Alignment.Bottom) {
        day.hours.forEachIndexed { hour, millis ->
            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.BottomCenter) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight((millis.toFloat() / top).coerceAtLeast(0.03f))
                        .background(
                            when {
                                millis == 0L -> Og.colors.onTile.copy(alpha = 0.10f)
                                hour == now -> Og.colors.symbol(null)
                                else -> Og.colors.symbol(null).copy(alpha = 0.55f)
                            },
                            shape,
                        ),
                )
            }
        }
    }
}

@Composable
private fun Invitation() {
    Text(stringResource(R.string.stats_label), 17f, Og.colors.onTileSubtle, FontWeight.SemiBold)
    Text(stringResource(R.string.usage_title), 40f, Og.colors.symbol(null), FontWeight.Light)
    BasicText(
        stringResource(R.string.usage_invite), Modifier.padding(top = Og.wp(10)),
        style = Og.text(20f, FontWeight.Normal, Og.colors.onTile),
    )
}

@Composable
private fun Text(text: String, size: Float, color: androidx.compose.ui.graphics.Color, weight: FontWeight = FontWeight.Normal) =
    BasicText(text, style = Og.text(size, weight, color), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
