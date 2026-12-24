package app.oglauncher.core.domain.safety

import app.oglauncher.core.domain.Cases
import org.junit.Assert.assertEquals
import org.junit.Test

class CrashReportTest {
    /** `;` stands for a new line. */
    @Test
    fun `every trace in the file`() = Cases.check("crashes.csv", 4) { (_, trace, cause, signature) ->
        val text = trace.replace(";", "\n\t")
        assertEquals(CrashCause.valueOf(cause), CrashReport.causeOf(text))
        assertEquals(signature, CrashReport.signature(text))
    }
}
