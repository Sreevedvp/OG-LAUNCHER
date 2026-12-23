package app.oglauncher.home.stats

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.oglauncher.core.design.Og
import app.oglauncher.core.domain.usage.AppUsage
import app.oglauncher.core.domain.usage.DayUsage
import app.oglauncher.core.domain.usage.PeriodUsage
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.core.domain.week.recordedSince
import app.oglauncher.home.R
import app.oglauncher.home.focus.FocusActivity
import app.oglauncher.home.focus.WideButton
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val padding @Composable get() = PaddingValues(Og.wp(24), Og.wp(6), Og.wp(24), 64.dp)

@Composable
fun Month(state: StatsState, onApp: (String) -> Unit) {
    val month = remember(state.month, state.recordingSince) { PeriodUsage.of(state.month.recordedSince(state.recordingSince), LocalDate.now()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            BasicText(UsageSummary.duration(month.average), style = Og.text(88f, FontWeight.Light, Og.colors.accent))
            BasicText(pluralStringResource(R.plurals.average_over, month.days, month.days), style = Og.text(23f, color = Og.colors.subtle))
            DayBars(state.month, stringResource(R.string.month_chart, UsageSummary.duration(month.average)))
            PeriodFacts(month)
            if (month.total > 0) HourPattern(month)
            Kinds(month.apps)
        }
        items(month.apps, key = { it.packageName }) { AppLine(it, state.apps[it.packageName], month.apps.first().millis, onApp) }
    }
}

/** One bar a day, with the first and last date below. */
@Composable
private fun DayBars(days: List<DayUsage>, description: String) {
    val date = remember { DateTimeFormatter.ofPattern("d MMM") }
    Bars(days.map { it.millis }, Modifier.padding(top = Og.wp(18)).fillMaxWidth().height(Og.wp(140)), description)
    Row(Modifier.fillMaxWidth().padding(top = Og.wp(4), bottom = Og.wp(18)), Arrangement.SpaceBetween) {
        listOfNotNull(days.firstOrNull(), days.getOrNull(days.size / 2), days.lastOrNull()).forEach { BasicText(date.format(it.date), style = Og.text(16f, color = Og.colors.subtle)) }
    }
}

@Composable
private fun PeriodFacts(period: PeriodUsage) {
    val date = remember { DateTimeFormatter.ofPattern("d MMM") }
    Facts(
        UsageSummary.duration(period.total) to R.string.fact_total,
        period.unlocksPerDay.toString() to R.string.fact_unlocks_day,
        UsageSummary.duration(period.longest) to R.string.fact_longest,
    )
    Facts(
        period.apps.size.toString() to R.string.fact_apps,
        (period.busiest?.let(date::format) ?: "–") to R.string.fact_busiest,
        (period.quietest?.let(date::format) ?: "–") to R.string.fact_quietest,
    )
}

@Composable
fun HourPattern(period: PeriodUsage) {
    SmallHeading(R.string.time_of_day)
    Bars(period.hours, Modifier.fillMaxWidth().height(Og.wp(90)), stringResource(R.string.time_of_day))
    Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(14)), Arrangement.SpaceBetween) {
        listOf("0", "6", "12", "18", "24").forEach { BasicText(it, style = Og.text(16f, color = Og.colors.subtle)) }
    }
}

@Composable
fun SmallHeading(text: Int) = BasicText(stringResource(text), Modifier.padding(top = Og.wp(18), bottom = Og.wp(8)), style = Og.text(34f, FontWeight.Light))

/** Time per kind of app, as the apps describe themselves to Android. */
@Composable
fun Kinds(apps: List<AppUsage>) {
    val context = LocalContext.current
    val other = stringResource(R.string.kind_other)
    val kinds by produceState(emptyList<Pair<String, Long>>(), apps) {
        value = withContext(Dispatchers.Default) {
            apps.groupBy { kindOf(context, it.packageName) ?: other }.mapValues { (_, list) -> list.sumOf { it.millis } }.toList().sortedByDescending { it.second }
        }
    }
    // With a single kind there is nothing to compare.
    if (kinds.size < 2) return
    SmallHeading(R.string.kinds)
    Column(Modifier.padding(bottom = Og.wp(26)), Arrangement.spacedBy(Og.wp(10))) {
        kinds.forEach { (name, millis) ->
            Column {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    BasicText(name, style = Og.text(21f))
                    BasicText(UsageSummary.duration(millis), style = Og.text(21f))
                }
                Box(Modifier.padding(top = Og.wp(4)).fillMaxWidth((millis.toFloat() / kinds.first().second.coerceAtLeast(1)).coerceIn(0.01f, 1f)).height(Og.wp(5)).background(Og.colors.accent))
            }
        }
    }
}

private fun kindOf(context: Context, packageName: String): String? = runCatching {
    ApplicationInfo.getCategoryTitle(context, context.packageManager.getApplicationInfo(packageName, 0).category)?.toString()
}.getOrNull()

/** Thirty days of one app. */
@Composable
fun AppPage(packageName: String, state: StatsState, days: List<DayUsage>) {
    val context = LocalContext.current
    val app = state.apps[packageName]
    val month = remember(days, state.recordingSince) { PeriodUsage.of(days.recordedSince(state.recordingSince), LocalDate.now()) }
    val used = days.count { it.millis > 0 }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            BasicText(app?.label ?: packageName, style = Og.text(54f, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(UsageSummary.duration(days.lastOrNull()?.millis ?: 0), style = Og.text(80f, FontWeight.Light, Og.colors.accent))
            BasicText(stringResource(R.string.today), style = Og.text(23f, color = Og.colors.subtle))
            DayBars(days, stringResource(R.string.month_chart, UsageSummary.duration(month.average)))
            Facts(
                UsageSummary.duration(month.average) to R.string.fact_average,
                UsageSummary.duration(month.total) to R.string.fact_total,
                used.toString() to R.string.fact_days_used,
            )
            Facts(
                month.opens.toString() to R.string.fact_opens,
                UsageSummary.duration(month.longest) to R.string.fact_longest,
                (month.busiest?.takeIf { month.total > 0 }?.let { DateTimeFormatter.ofPattern("d MMM").format(it) } ?: "–") to R.string.fact_busiest,
            )
            if (month.total > 0) HourPattern(month)
            Column(Modifier.padding(top = Og.wp(14)), Arrangement.spacedBy(Og.wp(12))) {
                if (app != null) WideButton(stringResource(R.string.set_limit), { context.startActivity(FocusActivity.limitIntent(context, packageName)) }, filled = true)
                WideButton(stringResource(R.string.app_info), {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
                })
            }
        }
    }
}
