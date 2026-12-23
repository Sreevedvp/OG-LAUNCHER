package app.oglauncher.core.domain.lock

/** The three clocks a phone offers. [elapsed] cannot be changed by the user but restarts with the phone. */
data class Clocks(val wall: Long, val elapsed: Long, val boot: Int)

/** What is saved about a running lock. [remaining] was true at [saved]. */
data class LockTimer(val remaining: Long, val saved: Clocks) {

    /**
     * Time left now. Changing the clock has no effect while the phone stays on. Across a restart only
     * the wall clock is left to go by, so it may end the lock early but can never make it longer.
     */
    fun remainingAt(now: Clocks): Long {
        val sameBoot = now.boot == saved.boot && now.elapsed >= saved.elapsed
        val passed = if (sameBoot) now.elapsed - saved.elapsed else now.wall - saved.wall
        return (remaining - passed.coerceAtLeast(0)).coerceIn(0, MAX_MS.coerceAtMost(remaining.coerceAtLeast(0)))
    }

    fun save(now: Clocks) = LockTimer(remainingAt(now), now)

    companion object {
        const val MIN_MS = 5 * 60_000L

        /** Limits the harm any mistake could do. A saved lock longer than this is not believed. */
        const val MAX_MS = 4 * 60 * 60_000L

        fun start(duration: Long, now: Clocks) = LockTimer(duration.coerceIn(MIN_MS, MAX_MS), now)

        /** Null when the saved values make no sense, which means: do not lock. */
        fun restore(remaining: Long, saved: Clocks): LockTimer? =
            if (remaining in 1..MAX_MS && saved.wall > 0 && saved.elapsed >= 0) LockTimer(remaining, saved) else null
    }
}

/** Ending early takes patience: hold the button, then wait, then confirm. */
object EarlyExit {
    const val HOLD_MS = 10_000L
    const val WAIT_MS = 60_000L

    /** Milliseconds until the exit may be confirmed. Asking before a restart does not count afterwards. */
    fun waitLeft(asked: Clocks, now: Clocks): Long =
        if (now.boot != asked.boot || now.elapsed < asked.elapsed) WAIT_MS else (WAIT_MS - (now.elapsed - asked.elapsed)).coerceAtLeast(0)
}
