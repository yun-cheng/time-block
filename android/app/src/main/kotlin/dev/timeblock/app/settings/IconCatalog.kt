package dev.timeblock.app.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Circle
import dev.timeblock.core.BlockCategories
import dev.timeblock.shared.symbolIcon
import java.text.Normalizer

/**
 * The icons the built-in activities use, found by the icon's own name ("fork.knife") or by the activities that use it
 * ("lunch", "meal"). Any other symbol with a stand-in (see [symbolIcon]) can be typed by its exact name.
 */
internal object IconCatalog {
    private class Entry(val symbol: String, val words: Set<String>)

    /** Each icon once, with the words it can be found by. */
    private val entries: List<Entry> by lazy {
        BlockCategories.defaults.groupBy { it.symbol }.filterKeys(::hasIcon).map { (symbol, categories) ->
            Entry(symbol, categories.flatMap { listOf(symbol, it.name) + it.keywords }.flatMap(::words).toSet())
        }
    }

    /** Icons with a word starting with every word of [query], plus the symbol named exactly [query]. */
    fun results(query: String): List<String> {
        val name = fold(query).trim()
        if (name.isEmpty()) return entries.map { it.symbol }
        val tokens = words(name)
        val found = entries.filter { icon -> tokens.all { token -> icon.words.any { it.startsWith(token) } } }
            .map { it.symbol }
        return if (name !in found && hasIcon(name)) listOf(name) + found else found
    }

    /** Whether [symbol] has an icon of its own here rather than the plain circle. */
    private fun hasIcon(symbol: String): Boolean = symbolIcon(symbol) !== Icons.Rounded.Circle

    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

    private fun words(text: String): List<String> =
        fold(text).split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotEmpty)
}
