package app.oglauncher.core.domain.usage

import app.oglauncher.core.domain.usage.UsageEventType.PAUSED
import app.oglauncher.core.domain.usage.UsageEventType.RESUMED
import app.oglauncher.core.domain.usage.UsageEventType.SCREEN_OFF
import app.oglauncher.core.domain.usage.UsageEventType.SHUTDOWN
import app.oglauncher.core.domain.usage.UsageEventType.STARTUP
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageTest {
    private val far = 1_000_000L

    @Test
    fun `moving between screens of one app is a single visit`() {
        val events = listOf(
            UsageEvent(1_000, RESUMED, "a", "One"), UsageEvent(5_000, PAUSED, "a", "One"),
            UsageEvent(5_050, RESUMED, "a", "Two"), UsageEvent(9_000, PAUSED, "a", "Two"),
        )
        assertEquals(listOf(AppSession("a", 1_000, 9_000)), SessionBuilder.build(events, far).sessions)
    }

    @Test
    fun `split screen counts both apps`() {
        val events = listOf(
            UsageEvent(0, RESUMED, "a", "A"), UsageEvent(10, RESUMED, "b", "B"),
            UsageEvent(5_000, PAUSED, "a", "A"), UsageEvent(9_000, SCREEN_OFF),
        )
        assertEquals(
            setOf(AppSession("a", 0, 5_000), AppSession("b", 10, 9_000)),
            SessionBuilder.build(events, far).sessions.toSet(),
        )
    }

    @Test
    fun `time lost to a shutdown is dropped`() {
        val events = listOf(
            UsageEvent(0, RESUMED, "a", "A"), UsageEvent(500, SHUTDOWN), UsageEvent(9_000, STARTUP),
            UsageEvent(10_000, RESUMED, "b", "B"), UsageEvent(12_000, PAUSED, "b", "B"),
        )
        assertEquals(listOf(AppSession("b", 10_000, 12_000)), SessionBuilder.build(events, far).sessions)
    }

    @Test
    fun `importing in pieces gives the same answer as all at once`() {
        val events = listOf(
            UsageEvent(1_000, RESUMED, "a", "A"), UsageEvent(4_000, PAUSED, "a", "A"),
            UsageEvent(4_100, RESUMED, "b", "B"), UsageEvent(20_000, PAUSED, "b", "B"),
            UsageEvent(20_300, RESUMED, "b", "C"), UsageEvent(30_000, PAUSED, "b", "C"),
        )
        val whole = SessionBuilder.build(events, far).sessions
        for (cut in 1_000L..31_000L step 150) {
            val first = SessionBuilder.build(events.filter { it.at < cut }, cut)
            val second = SessionBuilder.build(events.filter { it.at >= first.resumeFrom }, far)
            assertEquals("cut at $cut", whole, first.sessions + second.sessions)
        }
    }

    @Test
    fun `an app that is open now counts up to now`() {
        assertEquals(
            listOf(AppSession("a", 100, 7_000)),
            SessionBuilder.stillOpen(listOf(UsageEvent(100, RESUMED, "a", "A")), 7_000),
        )
    }

    @Test
    fun `a session over midnight is shared between both days`() {
        val zone = ZoneId.of("Asia/Kolkata")
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        val session = AppSession("a", at("2026-12-23T23:30"), at("2026-12-24T01:15"))
        val first = UsageSummary.day(LocalDate.parse("2026-12-23"), zone, listOf(session), emptyList())
        val second = UsageSummary.day(LocalDate.parse("2026-12-24"), zone, listOf(session), listOf(at("2026-12-24T08:00")))
        assertEquals(30 * 60_000L, first.hours[23])
        assertEquals(listOf(60L, 15L), second.hours.take(2).map { it / 60_000 })
        assertEquals(1 to 0, first.apps[0].opens to second.apps[0].opens)
        assertEquals(1, second.unlocks)
        assertEquals("1h 15m", UsageSummary.duration(second.millis))
    }
}
