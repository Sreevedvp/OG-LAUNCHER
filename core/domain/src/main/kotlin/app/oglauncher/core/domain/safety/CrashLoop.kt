package app.oglauncher.core.domain.safety

/** A home screen that keeps crashing leaves no way out, so it has to notice. */
object CrashLoop {
    private const val CRASHES = 3
    private const val WITHIN_MS = 2 * 60_000L

    /** The crashes still worth remembering, including the one happening [now]. Survives a clock that was set back. */
    fun add(earlier: List<Long>, now: Long): List<Long> = earlier.filter { now - it in 0..WITHIN_MS } + now

    fun isLooping(recent: List<Long>): Boolean = recent.size >= CRASHES
}
