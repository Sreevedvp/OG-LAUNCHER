package app.oglauncher.home.stats

import android.content.Context
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.UsageRepository
import app.oglauncher.core.domain.usage.UsageSummary
import app.oglauncher.core.domain.week.WeekAlert
import app.oglauncher.core.domain.week.WeekReview
import app.oglauncher.core.domain.week.recordedSince
import app.oglauncher.home.R
import app.oglauncher.home.focus.FocusNotices
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** An alert in words: a title and a line below it. */
fun WeekAlert.words(context: Context, appName: (String) -> String): Pair<String, String> {
    fun time(millis: Long) = UsageSummary.duration(millis)
    return when (this) {
        is WeekAlert.ScreenTime ->
            (if (percent > 0) context.getString(R.string.alert_up, percent) else context.getString(R.string.alert_down, -percent)) to
                context.getString(R.string.alert_compare, time(average), time(before))
        is WeekAlert.AppRising -> context.getString(R.string.alert_app, appName(packageName)) to context.getString(R.string.alert_app_text, time(extra))
        is WeekAlert.Unlocks -> context.getString(R.string.alert_unlocks) to context.getString(R.string.alert_unlocks_text, average, before)
        is WeekAlert.LateNights -> context.getString(R.string.alert_night) to context.getString(R.string.alert_night_text, time(average))
        is WeekAlert.LocksBroken -> context.getString(R.string.alert_locks, count) to context.getString(R.string.alert_locks_text)
    }
}

/** Sends the weekly review as one notification, once a week. */
class WeeklySender @Inject constructor(
    private val usage: UsageRepository,
    private val locks: LockRepository,
    private val apps: AppRepository,
    private val settings: SettingsRepository,
) {
    suspend fun sendIfDue(context: Context) {
        if (!settings.settings.first().weeklyReview || !usage.isAllowed() || !FocusNotices.allowed(context)) return
        val monday = WeekReview.due(LocalDateTime.now(), settings.weeklySent()) ?: return
        send(context, monday)
        settings.setWeeklySent(monday)
    }

    /** Covers the seven days before [end]. Says nothing when too little is known. */
    suspend fun send(context: Context, end: LocalDate) {
        val since = usage.firstRecordedAt.first()?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        val review = WeekReview.of(usage.days(end.minusDays(14), end.minusDays(1)).first().recordedSince(since), locks.past.first(), end)
        if (!review.isKnown) return
        val names = apps.installed.first().associate { it.packageName to it.label }
        val lines = review.alerts.map { it.words(context) { name -> names[name] ?: name }.first }.toMutableList()
        if (review.focusMinutes > 0) lines += context.getString(R.string.weekly_focus, UsageSummary.duration(review.focusMinutes * 60_000L))
        if (lines.isEmpty()) lines += context.getString(R.string.weekly_quiet)
        FocusNotices.weekly(context, context.getString(R.string.weekly_title, UsageSummary.duration(review.average)), lines)
    }
}
