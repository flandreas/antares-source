package io.antarescircuit.jabbah.base.text

/**
 * Used on the JS platform to parse property files as defined on the JVM platform, with the semantics of
 * `java.util.Properties.load`:
 * - Lines starting with `#` or `!` are comments, blank lines are ignored.
 * - The key ends at the first unescaped `=`, `:` or whitespace; the separator and surrounding whitespace are skipped.
 * - A line ending with an odd number of backslashes continues on the next line, without its leading whitespace.
 * - Escapes: `\n`, `\t`, `\r`, `\f`, `\uXXXX`; any other escaped character stands for itself (e.g. `\\`, `\=`).
 */
object PropertiesFileParser {

	private const val WHITESPACE = " \t\u000c"

	fun parse(text: String): Map<String, String> {
		val result = mutableMapOf<String, String>()
		val lines = text.split("\r\n", "\r", "\n")
		var i = 0
		while (i < lines.size) {
			var line = lines[i++].trimStart(*WHITESPACE.toCharArray())
			if (line.isEmpty() || line[0] == '#' || line[0] == '!') continue
			val logical = StringBuilder()
			while (continues(line)) {
				logical.append(line, 0, line.length - 1)
				if (i >= lines.size) {
					line = ""
					break
				}
				line = lines[i++].trimStart(*WHITESPACE.toCharArray())
			}
			logical.append(line)
			val (key, value) = splitKeyValue(logical)
			result[unescape(key)] = unescape(value)
		}
		return result
	}

	/** Whether [line] ends with an odd number of backslashes, i.e. continues on the next line. */
	private fun continues(line: String): Boolean = line.takeLastWhile { it == '\\' }.length % 2 == 1

	private fun splitKeyValue(line: CharSequence): Pair<String, String> {
		var end = 0
		while (end < line.length) {
			val c = line[end]
			if (c == '\\') {
				end += 2
				continue
			}
			if (c == '=' || c == ':' || c in WHITESPACE) break
			end++
		}
		end = end.coerceAtMost(line.length)
		var start = end
		while (start < line.length && line[start] in WHITESPACE) start++
		if (start < line.length && (line[start] == '=' || line[start] == ':')) start++
		while (start < line.length && line[start] in WHITESPACE) start++
		return line.substring(0, end) to line.substring(start)
	}

	private fun unescape(s: String): String {
		if ('\\' !in s) return s
		val result = StringBuilder(s.length)
		var i = 0
		while (i < s.length) {
			val c = s[i++]
			if (c != '\\' || i >= s.length) {
				result.append(c)
				continue
			}
			when (val e = s[i++]) {
				'n' -> result.append('\n')
				't' -> result.append('\t')
				'r' -> result.append('\r')
				'f' -> result.append('\u000c')
				'u' -> {
					val hex = s.substring(i, minOf(i + 4, s.length))
					require(hex.length == 4 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) { "Malformed \\uXXXX encoding" }
					result.append(hex.toInt(16).toChar())
					i += 4
				}
				else -> result.append(e)
			}
		}
		return result.toString()
	}
}
