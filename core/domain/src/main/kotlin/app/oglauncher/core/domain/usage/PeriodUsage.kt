package app.oglauncher.core.domain.usage

import java.time.LocalDate

/**
 * Several days added up. Leave out days that were not recorded. Totals include everything; what is said
 * "per day" leaves out the unfinished day, unless it is the only one.
 */
data class PeriodUsage(
    val days: Int,
    val total: Long,
    val average: Long,
    val unlocks: Int,
    val unlocksPerDay: Int,
    val opens: Int,
    val longest: Long,
    val busiest: LocalDate?,
    val quietest: LocalDate?,
    /** Average per hour of the day. */
    val hours: List<Long>,
    val apps: List<AppUsage>,
) {
    companion object {
        fun of(days: List<DayUsage>, unfinished: LocalDate? = null): PeriodUsage {
            val full = days.filter { it.date != unfinished }.ifEmpty { days }
            val apps = days.flatMap { it.apps }.groupBy { it.packageName }.map { (name, list) ->
                AppUsage(name, list.sumOf { it.millis }, list.sumOf { it.opens }, list.maxOf { it.longest })
            }.sortedByDescending { it.millis }
            val total = days.sumOf { it.millis }
            val count = full.size.coerceAtLeast(1)
            return PeriodUsage(
                days = full.size,
                total = total,
                average = full.sumOf { it.millis } / count,
                unlocks = days.sumOf { it.unlocks },
                unlocksPerDay = full.sumOf { it.unlocks } / count,
                opens = apps.sumOf { it.opens },
                longest = apps.maxOfOrNull { it.longest } ?: 0,
                busiest = days.maxByOrNull { it.millis }?.date,
                quietest = full.minByOrNull { it.millis }?.date,
                hours = List(24) { hour -> full.sumOf { it.hours.getOrElse(hour) { 0 } } / count },
                apps = apps,
            )
        }
    }
}
