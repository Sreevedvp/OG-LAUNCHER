package app.oglauncher.core.data

import app.oglauncher.core.data.db.LimitDao
import app.oglauncher.core.data.db.LimitRow
import app.oglauncher.core.domain.limits.LimitEngine
import app.oglauncher.core.domain.limits.LimitRule
import app.oglauncher.core.domain.limits.LimitStatus
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class LimitNews { WARNED, REACHED }

@Singleton
class LimitRepository @Inject constructor(private val dao: LimitDao, private val usage: UsageRepository) {

    val rules: Flow<List<LimitRule>> = dao.observe().map { rows -> rows.map { it.toRule() } }

    fun statuses(today: LocalDate): Flow<List<LimitStatus>> =
        combine(rules, usage.days(today, today), dao.observeEvents(today.toString())) { rules, days, events ->
            LimitEngine.check(
                rules, today.dayOfWeek,
                used = days.last().apps.associate { it.packageName to it.millis },
                snoozes = events.filter { it.kind == SNOOZE }.associate { it.ruleId to it.count },
            )
        }

    /** Fresh from the phone, for the moments when an answer is needed now. */
    suspend fun current(): List<LimitStatus> {
        usage.refresh()
        return statuses(LocalDate.now()).first()
    }

    /** One rule per app: saving again replaces it. */
    suspend fun save(packageName: String?, minutes: Int, days: Set<DayOfWeek>, block: Boolean) =
        dao.save(LimitRow(dao.idFor(packageName.orEmpty()) ?: 0, packageName.orEmpty(), minutes, days.fold(0) { mask, day -> mask or (1 shl day.ordinal) }, block))

    suspend fun delete(id: Long) = dao.delete(id)

    /** True only the first time in a day. */
    suspend fun isNews(ruleId: Long, news: LimitNews): Boolean = dao.record(ruleId, LocalDate.now().toString(), news.name) == 1

    suspend fun snooze(ruleId: Long) {
        val today = LocalDate.now().toString()
        if ((dao.count(ruleId, today, SNOOZE) ?: 0) < LimitEngine.SNOOZES_PER_DAY) dao.record(ruleId, today, SNOOZE)
    }

    suspend fun snoozesLeft(ruleId: Long): Int =
        (LimitEngine.SNOOZES_PER_DAY - (dao.count(ruleId, LocalDate.now().toString(), SNOOZE) ?: 0)).coerceAtLeast(0)

    private fun LimitRow.toRule() = LimitRule(
        id, packageName.ifEmpty { null }, minutes, DayOfWeek.entries.filterTo(HashSet()) { days and (1 shl it.ordinal) != 0 }, block,
    )

    private companion object {
        const val SNOOZE = "SNOOZE"
    }
}
