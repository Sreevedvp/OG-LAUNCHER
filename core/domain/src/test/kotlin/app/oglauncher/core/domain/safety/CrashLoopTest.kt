package app.oglauncher.core.domain.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLoopTest {
    private fun crashesAt(vararg seconds: Long) = seconds.fold(emptyList<Long>()) { list, at -> CrashLoop.add(list, at * 1_000) }

    @Test
    fun `three crashes close together are a loop`() = assertTrue(CrashLoop.isLooping(crashesAt(0, 20, 60)))

    @Test
    fun `two are not`() = assertFalse(CrashLoop.isLooping(crashesAt(0, 1)))

    @Test
    fun `three spread over the day are not`() = assertFalse(CrashLoop.isLooping(crashesAt(0, 3_600, 7_200)))

    @Test
    fun `a clock set back forgets crashes from the future`() = assertEquals(listOf(5_000L), crashesAt(1_000, 1_001, 5))
}
