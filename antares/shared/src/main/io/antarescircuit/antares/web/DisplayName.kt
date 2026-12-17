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
