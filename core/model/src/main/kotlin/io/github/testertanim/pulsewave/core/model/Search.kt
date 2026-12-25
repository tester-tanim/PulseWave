package io.github.testertanim.pulsewave.core.model

import java.text.Normalizer
import java.util.Locale

/** The accents that sit on Latin letters. Bangla vowel signs are elsewhere and stay. */
private val LATIN_ACCENTS = Regex("[\\u0300-\\u036F]")
/** Invisible marks that only change how Bangla letters are joined on screen. */
private val JOINERS = Regex("[\\u200C\\u200D]")
private val SPACES = Regex("\\s+")

/** The older way of typing the letter khanda ta, and the letter itself. */
private const val OLD_KHANDA_TA = "\u09A4\u09CD\u200D"
private const val KHANDA_TA = "\u09CE"

/**
 * Text in the form that search compares: lower case, without Latin accents, and with one
 * spelling for letters that Unicode can write in more than one way.
 */
fun searchKey(text: String): String {
    val apart = Normalizer.normalize(text.replace(OLD_KHANDA_TA, KHANDA_TA), Normalizer.Form.NFD)
    val plain = apart.replace(LATIN_ACCENTS, "").replace(JOINERS, "")
    return Normalizer.normalize(plain, Normalizer.Form.NFC)
        .lowercase(Locale.ROOT)
        .replace(SPACES, " ")
        .trim()
}

/** Finds things by the words in them. Build one for a list, then ask it as often as needed. */
class SearchIndex<T>(
    items: List<T>,
    name: (T) -> String,
    others: (T) -> List<String?> = { emptyList() },
) {
    private class Entry<T>(val item: T, val name: String, val all: String)

    private val entries = items.map { item ->
        val key = searchKey(name(item))
        val rest = others(item).filterNotNull().map(::searchKey)
        Entry(item, key, (listOf(key) + rest).joinToString("\n"))
    }

    /**
     * Everything that holds each word of [query]. Matches in the name come first; otherwise
     * the list keeps the order it had.
     */
    fun find(query: String): List<T> {
        val wanted = searchKey(query)
        if (wanted.isEmpty()) return emptyList()
        val words = wanted.split(' ')
        return entries
            .filter { entry -> words.all { it in entry.all } }
            .sortedBy { rank(it.name, wanted, words) }
            .map { it.item }
    }

    private fun rank(name: String, wanted: String, words: List<String>) = when {
        name.startsWith(wanted) -> 0
        " $wanted" in name -> 1
        wanted in name -> 2
        words.all { it in name } -> 3
        else -> 4
    }
}
