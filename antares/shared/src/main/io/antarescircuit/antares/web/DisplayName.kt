package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.richtext.AbstractFragmentPart
import io.antarescircuit.jabbah.base.richtext.RichTextParser

/**
 * A name (possibly with rich-text markup, which the desktop renders) as readable plain text. Overlines become combining
 * overlines ("!(CLR)" reads C̅L̅R̅) and bold/italic markers are dropped, but sub- and superscripts keep their marker so
 * no characters are lost ("Parent_v2" stays "Parent_v2", where stripping all markup would read "Parent2").
 */
internal fun displayName(text: String?): String {
	if (text.isNullOrEmpty()) return ""
	val richText = try { RichTextParser(text).parse() } catch (_: Throwable) { return text }
	val result = StringBuilder()
	fun styled(part: AbstractFragmentPart) = buildString {
		part.styledText.chunks.forEach { chunk ->
			chunk.text.forEach { c ->
				append(c)
				if (chunk.style.overlineLevel > 0 && !c.isWhitespace()) append('\u0305')
			}
		}
	}
	fun script(marker: Char, part: AbstractFragmentPart?) {
		val s = part?.let(::styled) ?: return
		result.append(marker).append(if (s.length == 1) s else "($s)")
	}
	richText.children.forEach { fragment ->
		result.append(styled(fragment.text))
		script('_', fragment.subscript)
		script('^', fragment.superscript)
	}
	return result.toString()
}

/**
 * The inverse of [displayName] for a name edited from its displayed form: overlined runs ("C̅L̅R̅") become overline
 * markup ("!(CLR)") again. Sub- and superscript markers were kept by [displayName], so they round-trip as typed.
 */
internal fun nameFromDisplay(text: String): String {
	if ('̅' !in text) return text
	val result = StringBuilder()
	var i = 0
	while (i < text.length) {
		if (i + 1 < text.length && text[i + 1] == '̅') {
			result.append("!(")
			while (i + 1 < text.length && text[i + 1] == '̅') {
				result.append(text[i])
				i += 2
				// Spaces inside an overlined run aren't overlined themselves
				while (i < text.length && text[i] == ' ' && i + 2 < text.length && text[i + 2] == '̅') result.append(text[i++])
			}
			result.append(')')
		} else {
			result.append(text[i++])
		}
	}
	return result.toString()
}
