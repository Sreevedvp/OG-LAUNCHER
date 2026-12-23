package app.oglauncher.core.domain.usage

import app.oglauncher.core.domain.Cases
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageScenariosTest {
    private class Scenario(val name: String, val events: List<UsageEvent>, val visits: Set<AppSession>)

    private val scenarios = File(checkNotNull(javaClass.getResource("/cases/usage")).toURI()).listFiles().orEmpty().map { file ->
        val lines = Cases.lines("usage/${file.name}")
        val split = lines.indexOf("=>")
        Scenario(
            file.nameWithoutExtension,
            lines.take(split).map { it.split('|') }.map { (type, app, screen, at) -> UsageEvent(at.toLong(), UsageEventType.valueOf(type), app, screen) },
            lines.drop(split + 1).map { it.split('|') }.map { (app, start, end) -> AppSession(app, start.toLong(), end.toLong()) }.toSet(),
        )
    }

    @Test
    fun `each scenario gives the expected visits`() {
        assertTrue(scenarios.size >= 6)
        scenarios.forEach { assertEquals(it.name, it.visits, SessionBuilder.build(it.events, 10_000_000).sessions.toSet()) }
    }

    /** The phone may import at any moment. Where the cut falls must not matter. */
    @Test
    fun `each scenario gives the same visits however it is cut up`() = scenarios.forEach { scenario ->
        val last = scenario.events.maxOf { it.at }
        for (cut in 1..last step (last / 400).coerceAtLeast(1)) {
            val first = SessionBuilder.build(scenario.events.filter { it.at < cut }, cut)
            val rest = SessionBuilder.build(scenario.events.filter { it.at >= first.resumeFrom }, 10_000_000)
            assertEquals("${scenario.name} cut at $cut", scenario.visits, (first.sessions + rest.sessions).toSet())
        }
    }

    @Test
    fun `the tracker ends each scenario with an empty screen`() = scenarios.forEach { scenario ->
        val tracker = ForegroundTracker()
        scenario.events.forEach { tracker.apply(listOf(it)) }
        assertEquals(scenario.name, emptyList<String>(), tracker.onScreen)
    }

    @Test
    fun `the tracker sees both halves of a split screen`() {
        val tracker = ForegroundTracker()
        tracker.apply(listOf(UsageEvent(1, UsageEventType.RESUMED, "maps", "A"), UsageEvent(2, UsageEventType.RESUMED, "chat", "B")))
        assertEquals(listOf("maps", "chat"), tracker.onScreen)
    }
}
