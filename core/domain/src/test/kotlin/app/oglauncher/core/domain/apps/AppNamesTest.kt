package app.oglauncher.core.domain.apps

import app.oglauncher.core.domain.Cases
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNamesTest {
    @Test
    fun `every name lands under its letter`() = Cases.check("app_names.csv", 2) { (name, letter) ->
        assertEquals(letter.single(), AppIndex.letterFor(name))
    }

    @Test
    fun `no app is ever lost from the list or from search`() {
        val names = Cases.rows("app_names.csv").map { it[0] }
        assertEquals(names.toSet(), AppIndex.group(names, Locale.ENGLISH) { it }.flatMap { it.items }.toSet())
        names.filter { it.isNotBlank() }.forEach { name -> assertTrue(name, name in AppIndex.search(names, name) { it }) }
    }
}
