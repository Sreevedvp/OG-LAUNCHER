package app.oglauncher.core.domain.apps

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIndexTest {
    @Test
    fun `finds the group for each kind of name`() {
        assertEquals('a', AppIndex.letterFor("Adobe"))
        assertEquals('e', AppIndex.letterFor("Évernote"))
        assertEquals('#', AppIndex.letterFor("500px"))
        assertEquals('b', AppIndex.letterFor("  (Beta)"))
        assertEquals(AppIndex.OTHER, AppIndex.letterFor("മലയാളം"))
        assertEquals('#', AppIndex.letterFor("!!!"))
    }

    @Test
    fun `groups in order and sorts ignoring case`() {
        val groups = AppIndex.group(listOf("beta", "Zed", "2048", "Alpha", "Bank"), Locale.ENGLISH) { it }
        assertEquals(listOf('#', 'a', 'b', 'z'), groups.map { it.letter })
        assertEquals(listOf("Bank", "beta"), groups[2].items)
    }

    @Test
    fun `search prefers the start of the name`() {
        val apps = listOf("Google Maps", "Maps", "Bitmaps", "Clock")
        assertEquals(listOf("Maps", "Google Maps", "Bitmaps"), AppIndex.search(apps, "map") { it })
        assertTrue(AppIndex.search(apps, "  ") { it }.isEmpty())
    }
}
