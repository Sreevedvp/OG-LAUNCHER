package app.oglauncher.core.domain.apps

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

data class LetterGroup<T>(val letter: Char, val items: List<T>)

/** Alphabetical grouping and search for the app list. */
object AppIndex {
    const val DIGITS = '#'

    /** Letters from scripts without an a-z form share one group, shown as a globe. */
    const val OTHER = '\u2026'

    val allLetters: List<Char> = listOf(DIGITS) + ('a'..'z') + OTHER

    private val marks = Regex("\\p{Mn}+")

    fun letterFor(label: String): Char {
        val first = plain(label).firstOrNull { it.isLetterOrDigit() } ?: return DIGITS
        return when {
            first in 'a'..'z' -> first
            first.isDigit() -> DIGITS
            else -> OTHER
        }
    }

    fun <T> group(items: List<T>, locale: Locale = Locale.getDefault(), label: (T) -> String): List<LetterGroup<T>> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
        val byLetter = items.groupBy { letterFor(label(it)) }
        return allLetters.mapNotNull { letter ->
            byLetter[letter]?.let { group ->
                LetterGroup(letter, group.sortedWith { a, b -> collator.compare(label(a), label(b)) })
            }
        }
    }

    /** Matches the start of any word first, then anywhere inside the name. */
    fun <T> search(items: List<T>, query: String, label: (T) -> String): List<T> {
        val wanted = plain(query.trim())
        if (wanted.isEmpty()) return emptyList()
        return items.mapNotNull { item ->
            val name = plain(label(item))
            val rank = when {
                name.startsWith(wanted) -> 0
                name.split(' ', '-', '.').any { it.startsWith(wanted) } -> 1
                name.contains(wanted) -> 2
                else -> return@mapNotNull null
            }
            Triple(rank, name, item)
        }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
    }

    private fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase(Locale.ROOT)
}
