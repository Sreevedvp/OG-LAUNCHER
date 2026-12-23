package app.oglauncher.core.domain.usage

enum class UsageEventType { RESUMED, PAUSED, SCREEN_OFF, SHUTDOWN, STARTUP }

data class UsageEvent(val at: Long, val type: UsageEventType, val packageName: String = "", val activity: String = "")

data class AppSession(val packageName: String, val start: Long, val end: Long)

/**
 * @property resumeFrom where the next import must start, so an app still open now is counted once and in full.
 */
data class SessionResult(val sessions: List<AppSession>, val resumeFrom: Long)

/** Turns raw "screen appeared / disappeared" events into time spent per app. */
object SessionBuilder {
    /** Moving between two screens of one app leaves a tiny gap that is not a new visit. */
    const val SAME_VISIT_GAP_MS = 1_000L

    private class Open(val start: Long, val activities: MutableSet<String>)

    fun build(events: List<UsageEvent>, windowEnd: Long): SessionResult {
        val open = LinkedHashMap<String, Open>()
        val done = ArrayList<AppSession>()

        fun close(packageName: String, at: Long) {
            val session = open.remove(packageName) ?: return
            if (at <= session.start) return
            val previous = done.lastOrNull()
            if (previous != null && previous.packageName == packageName && session.start - previous.end <= SAME_VISIT_GAP_MS) {
                done[done.lastIndex] = previous.copy(end = at)
            } else {
                done += AppSession(packageName, session.start, at)
            }
        }

        events.sortedBy { it.at }.forEach { event ->
            when (event.type) {
                UsageEventType.RESUMED ->
                    open.getOrPut(event.packageName) { Open(event.at, HashSet()) }.activities += event.activity
                UsageEventType.PAUSED -> open[event.packageName]?.let {
                    it.activities -= event.activity
                    if (it.activities.isEmpty()) close(event.packageName, event.at)
                }
                UsageEventType.SCREEN_OFF -> open.keys.toList().forEach { close(it, event.at) }
                // The real end is unknown, and Android's guidance is to drop these.
                UsageEventType.SHUTDOWN, UsageEventType.STARTUP -> open.clear()
            }
        }
        // Step back past the merge gap, so a visit continuing right now still joins up next time.
        val lastEnd = done.lastOrNull()?.takeIf { windowEnd - it.end <= SAME_VISIT_GAP_MS }?.start
        val openStarts = open.map { (name, session) ->
            done.lastOrNull()?.takeIf { it.packageName == name && session.start - it.end <= SAME_VISIT_GAP_MS }?.start ?: session.start
        }
        val resumeFrom = (openStarts + listOfNotNull(lastEnd, windowEnd)).min()
        return SessionResult(done.filter { it.start < resumeFrom }, resumeFrom)
    }

    /** What is on screen now, so today's total can include it. */
    fun stillOpen(events: List<UsageEvent>, now: Long): List<AppSession> =
        build(events + UsageEvent(now, UsageEventType.SCREEN_OFF), now + SAME_VISIT_GAP_MS + 1).sessions
}
