package app.oglauncher.core.domain.limits

import java.time.DayOfWeek

/** @property packageName null for a limit on the whole phone. */
data class LimitRule(
    val id: Long,
    val packageName: String?,
    val minutes: Int,
    val days: Set<DayOfWeek>,
    val block: Boolean,
)

enum class LimitStage { CLEAR, WARN, REACHED }

/** @property leftMs time until the limit, zero once reached */
data class LimitStatus(val rule: LimitRule, val stage: LimitStage, val usedMs: Long, val allowedMs: Long) {
    val leftMs: Long get() = (allowedMs - usedMs).coerceAtLeast(0)

    /** Time until the stage could change next, or null if it no longer can today. */
    val untilNextStageMs: Long?
        get() = when (stage) {
            LimitStage.CLEAR -> (LimitEngine.warnAt(allowedMs) - usedMs).coerceAtLeast(0)
            LimitStage.WARN -> leftMs
            LimitStage.REACHED -> null
        }
}

object LimitEngine {
    const val WARN_PERCENT = 80
    const val SNOOZE_MINUTES = 10
    const val SNOOZES_PER_DAY = 2

    internal fun warnAt(allowedMs: Long) = allowedMs * WARN_PERCENT / 100

    /**
     * @param used today's time per app in milliseconds
     * @param snoozes how often each rule was put off today
     */
    fun check(rules: List<LimitRule>, day: DayOfWeek, used: Map<String, Long>, snoozes: Map<Long, Int> = emptyMap()): List<LimitStatus> =
        rules.filter { day in it.days && it.minutes > 0 }.map { rule ->
            val spent = if (rule.packageName == null) used.values.sum() else used[rule.packageName] ?: 0
            val extra = (snoozes[rule.id] ?: 0).coerceIn(0, SNOOZES_PER_DAY) * SNOOZE_MINUTES
            val allowed = (rule.minutes + extra) * 60_000L
            val stage = when {
                spent >= allowed -> LimitStage.REACHED
                spent >= warnAt(allowed) -> LimitStage.WARN
                else -> LimitStage.CLEAR
            }
            LimitStatus(rule, stage, spent, allowed)
        }

    /** The rule that stops [packageName] right now, preferring the app's own over the whole phone's. */
    fun blocking(statuses: List<LimitStatus>, packageName: String): LimitStatus? =
        statuses.filter { it.stage == LimitStage.REACHED && it.rule.block && (it.rule.packageName == null || it.rule.packageName == packageName) }
            .minByOrNull { if (it.rule.packageName == null) 1 else 0 }
}
