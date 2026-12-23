package app.oglauncher.core.domain.lock

import app.oglauncher.core.domain.limits.LimitEngine
import app.oglauncher.core.domain.limits.LimitStatus

sealed interface Verdict {
    data object Allow : Verdict
    data class StoppedByLock(val packageName: String) : Verdict
    data class StoppedByLimit(val packageName: String, val status: LimitStatus) : Verdict
}

/**
 * Decides whether what is on screen may stay there.
 *
 * Only apps a person can open from a launcher are ever stopped. The lock screen, keyboard, permission
 * dialogs and other system parts are not in [stoppable], so they always get through.
 */
data class Guard(
    val stoppable: Set<String>,
    /** Phone, settings, alarms and this launcher. Nothing may take these away. */
    val always: Set<String>,
    /** Null when no lock is running. */
    val lockAllows: Set<String>?,
    val limits: List<LimitStatus>,
    /** Ringing, or in a phone or internet call. */
    val inCall: Boolean,
) {
    fun judge(onScreen: Collection<String>): Verdict {
        if (inCall) return Verdict.Allow
        val candidates = onScreen.filter { it in stoppable && it !in always }
        if (lockAllows != null) candidates.firstOrNull { it !in lockAllows }?.let { return Verdict.StoppedByLock(it) }
        candidates.forEach { app -> LimitEngine.blocking(limits, app)?.let { return Verdict.StoppedByLimit(app, it) } }
        return Verdict.Allow
    }
}
