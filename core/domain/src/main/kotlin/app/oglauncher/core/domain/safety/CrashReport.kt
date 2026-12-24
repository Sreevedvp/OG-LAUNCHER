package app.oglauncher.core.domain.safety

/** What probably went wrong, for people who do not read stack traces. */
enum class CrashCause { DAMAGED_DATA, OUT_OF_MEMORY, STORAGE_FULL, PERMISSION, BACKGROUND, FROZE, STOPPED, NATIVE, BUG }

object CrashReport {
    private const val OURS = "app.oglauncher"
    private val exception = Regex("""^(?:Caused by: )?((?:[\w$]+\.)+[\w$]*(?:Exception|Error|Throwable|Death)\w*)(?::\s*(.*))?$""")

    fun causeOf(trace: String): CrashCause = when {
        has(trace, "database disk image is malformed", "file is not a database", "CorruptionException") -> CrashCause.DAMAGED_DATA
        has(trace, "No space left on device", "ENOSPC", "database or disk is full") -> CrashCause.STORAGE_FULL
        has(trace, "OutOfMemoryError") -> CrashCause.OUT_OF_MEMORY
        has(trace, "ForegroundServiceStartNotAllowedException", "ForegroundServiceDidNotStartInTimeException", "BackgroundServiceStartNotAllowedException") -> CrashCause.BACKGROUND
        has(trace, "SecurityException", "BadTokenException") -> CrashCause.PERMISSION
        else -> CrashCause.BUG
    }

    /**
     * The same for every crash with the same root: the innermost error and the first line of our own code
     * under it, or the very first line if none of it is ours. Line numbers stay out, so an update that only
     * moves code does not make it look like a new crash.
     */
    fun signature(trace: String): String {
        val lines = trace.lines().map { it.trim() }
        val root = lines.indexOfLast { exception.matches(it) }
        if (root < 0) return lines.firstOrNull { it.isNotEmpty() }.orEmpty().take(120)
        val name = checkNotNull(exception.find(lines[root])).groupValues[1].substringAfterLast('.')
        val calls = lines.drop(root + 1).filter { it.startsWith("at ") }.ifEmpty { lines.filter { it.startsWith("at ") } }
        val place = (calls.firstOrNull { OURS in it } ?: calls.firstOrNull()) ?: return name
        return name + " in " + place.removePrefix("at ").substringBefore('(').split('.').takeLast(2).joinToString(".")
    }

    private fun has(trace: String, vararg words: String) = words.any { it in trace }
}
