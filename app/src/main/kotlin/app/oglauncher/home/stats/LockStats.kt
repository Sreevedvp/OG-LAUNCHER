package app.oglauncher.home.stats

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.design.tilt
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.core.domain.week.LockRecord
import app.oglauncher.core.domain.week.WeekAlert
import app.oglauncher.home.R
import app.oglauncher.home.focus.FocusActivity
import app.oglauncher.home.focus.WideButton
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

private fun minutes(count: Int) = UsageSummary.duration(count * 60_000L)

/** Everything lock mode remembers. */
@Composable
fun LockStats(state: StatsState) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now()
    val week = List(7) { today.minusDays(6L - it) }
    val done = state.locks.filter { it.completed }
    val perDay = week.map { day -> done.filter { it.date == day }.sumOf { it.minutes } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Og.wp(24), Og.wp(6), Og.wp(24), 64.dp)) {
        item {
            BasicText(minutes(perDay.sum()), style = Og.text(88f, FontWeight.Light, Og.colors.accent))
            BasicText(stringResource(R.string.focused_week), style = Og.text(23f, color = Og.colors.subtle))
            Bars(perDay.map { it.toLong() }, Modifier.padding(top = Og.wp(18)).fillMaxWidth().height(Og.wp(120)), stringResource(R.string.focus_chart, minutes(perDay.sum())))
            Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(18))) {
                week.forEach {
                    BasicText(it.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), Modifier.weight(1f), style = Og.text(16f, color = Og.colors.subtle).copy(textAlign = TextAlign.Center), maxLines = 1)
                }
            }
            Facts(
                state.focus.streakDays.toString() to R.string.day_streak,
                state.focus.completed.toString() to R.string.locks_done,
                (state.locks.size - done.size).toString() to R.string.ended_early,
            )
            Facts(
                minutes(state.focus.minutes) to R.string.focused_total,
                minutes(done.maxOfOrNull { it.minutes } ?: 0) to R.string.longest_lock,
                state.locks.sumOf { it.attempts }.toString() to R.string.tries_stopped,
            )
            WideButton(stringResource(R.string.open_lock), { context.startActivity(Intent(context, FocusActivity::class.java)) }, Modifier.padding(top = Og.wp(8)), filled = true)
            BasicText(stringResource(R.string.past_locks), Modifier.padding(top = Og.wp(28), bottom = Og.wp(8)), style = Og.text(34f, FontWeight.Light))
            if (state.locks.isEmpty()) BasicText(stringResource(R.string.no_locks), style = Og.text(21f, color = Og.colors.subtle))
        }
        items(state.locks.take(50)) { PastLockLine(it) }
    }
}

@Composable
fun Facts(vararg facts: Pair<String, Int>) {
    Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(12)), Arrangement.spacedBy(Og.wp(12))) {
        facts.forEach { (value, label) ->
            Column(Modifier.weight(1f).tileSurface().padding(Og.wp(14), Og.wp(12))) {
                BasicText(value, style = Og.text(30f, FontWeight.Light, Og.colors.symbol(null)), maxLines = 1, softWrap = false)
                BasicText(stringResource(label), style = Og.text(16f, color = Og.colors.onTileSubtle), maxLines = 1)
            }
        }
    }
}

@Composable
private fun PastLockLine(lock: LockRecord) {
    val time = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) }
    Row(Modifier.fillMaxWidth().padding(vertical = Og.wp(9)), Arrangement.spacedBy(Og.wp(14)), Alignment.CenterVertically) {
        Box(Modifier.size(Og.wp(12)).background(if (lock.completed) Og.colors.accent else Og.colors.disabledText, CircleShape))
        Column(Modifier.weight(1f)) {
            BasicText(minutes(lock.minutes), style = Og.text(24f))
            BasicText(time.format(lock.startedAt), style = Og.text(17f, color = Og.colors.subtle))
        }
        BasicText(stringResource(if (lock.completed) R.string.lock_done else R.string.ended_early), style = Og.text(19f, color = Og.colors.subtle))
    }
}

/** One line about lock mode on the page for today. */
@Composable
fun FocusToday(state: StatsState) {
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth().padding(bottom = Og.wp(20)).tileSurface().padding(Og.wp(16), Og.wp(14)), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        BasicText(stringResource(R.string.focus_today), style = Og.text(21f, color = Og.colors.onTile))
        BasicText(minutes(state.locks.filter { it.completed && it.date == today }.sumOf { it.minutes }), style = Og.text(26f, FontWeight.SemiBold, Og.colors.symbol(null)))
    }
}

@Composable
fun WeeklyAlerts(state: StatsState) {
    val review = state.review ?: return
    val context = LocalContext.current
    Column(Modifier.padding(bottom = Og.wp(26)), Arrangement.spacedBy(Og.wp(10))) {
        BasicText(stringResource(R.string.weekly_alerts), style = Og.text(34f, FontWeight.Light))
        BasicText(stringResource(R.string.weekly_window), style = Og.text(17f, color = Og.colors.subtle))
        if (review.alerts.isEmpty()) Notice(stringResource(if (review.isKnown) R.string.weekly_quiet else R.string.weekly_wait), null, null)
        review.alerts.forEach { alert ->
            val (title, text) = alert.words(context) { state.apps[it]?.label ?: it }
            Notice(title, text, (alert as? WeekAlert.AppRising)?.let { { context.startActivity(FocusActivity.limitIntent(context, it.packageName)) } })
        }
    }
}

@Composable
private fun Notice(title: String, text: String?, onClick: (() -> Unit)?) {
    val tap = if (onClick != null) Modifier.tilt().clickable(remember { MutableInteractionSource() }, null, onClick = onClick) else Modifier
    Column(tap.fillMaxWidth().tileSurface().padding(Og.wp(16), Og.wp(12))) {
        BasicText(title, style = Og.text(22f, FontWeight.SemiBold, Og.colors.onTile))
        if (text != null) BasicText(text, style = Og.text(18f, color = Og.colors.onTileSubtle))
    }
}
