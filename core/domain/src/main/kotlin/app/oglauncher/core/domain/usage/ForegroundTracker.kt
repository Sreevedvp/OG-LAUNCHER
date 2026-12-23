package app.oglauncher.core.domain.usage

/** Follows events as they arrive and knows which apps are on screen: several in split screen. */
class ForegroundTracker {
    private val open = LinkedHashMap<String, MutableSet<String>>()

    /** Most recently opened last. */
    val onScreen: List<String> get() = open.keys.toList()

    fun apply(events: List<UsageEvent>) = events.forEach { event ->
        when (event.type) {
            UsageEventType.RESUMED -> {
                val activities = open.remove(event.packageName) ?: HashSet()
                open[event.packageName] = activities.apply { add(event.activity) }
            }
            UsageEventType.PAUSED -> open[event.packageName]?.let {
                it -= event.activity
                if (it.isEmpty()) open -= event.packageName
            }
            UsageEventType.SCREEN_OFF, UsageEventType.SHUTDOWN, UsageEventType.STARTUP -> open.clear()
        }
    }
}
