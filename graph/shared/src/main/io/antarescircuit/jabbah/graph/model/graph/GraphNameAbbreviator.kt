package io.antarescircuit.jabbah.graph.model.graph

import io.antarescircuit.jabbah.base.richtext.RichTextLexer
import io.antarescircuit.jabbah.graph.model.Graph

/**
 * Abbreviates the name of a [Graph] such that it is short enough to be
 * placed within a narrow symbol.
 */
object GraphNameAbbreviator {

	/** Names up to this many visible characters are shown in full, e.g. "Halbaddierer" or "Full Adder". */
	private const val MAX_FULL_LENGTH = 12

	/** At most this many initials, e.g. "MFC" for "My first circuit". */
	private const val MAX_INITIALS = 4

	/** Characters of a single long word that are kept, e.g. "THI" for "Thisisaverylongword". */
	private const val MAX_PREFIX = 3

	fun abbreviate(name: String): String {
		val visible = codePoints(name.filterNot { RichTextLexer.CONTROL_CHARS.contains(it) }.trim())
		if (visible.filterNot { it.isBlank() }.size <= MAX_FULL_LENGTH) {
			// Short enough: the name itself, with its rich text (e.g. an index)
			return name.trim()
		}
		val words = name
			.split(' ', '\t', '\n', '-', '_')
			.map { codePoints(it.filterNot { c -> c.isWhitespace() || RichTextLexer.CONTROL_CHARS.contains(c) }) }
			.filter { it.isNotEmpty() }
		if (words.size > 1) {
			// Initials; a number is kept whole, as in "4-Bit Adder" → "4BA"
			return words
				.joinToString("") { word -> if (word.all { it.all(Char::isDigit) }) word.joinToString("") else word.first().uppercase() }
				.let { codePoints(it).take(MAX_INITIALS).joinToString("") }
		}
		return visible.filterNot { it.isBlank() }.take(MAX_PREFIX).joinToString("").uppercase()
	}

	/** The characters of [text] as strings, keeping surrogate pairs (e.g. emoji) together and dropping variation selectors. */
	private fun codePoints(text: String): List<String> {
		val result = mutableListOf<String>()
		var i = 0
		while (i < text.length) {
			val c = text[i]
			val end = if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) i + 2 else i + 1
			if (c !in '\uFE00'..'\uFE0F') result.add(text.substring(i, end))
			i = end
		}
		return result
	}
}
