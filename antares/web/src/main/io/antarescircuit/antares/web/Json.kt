package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.richtext.AbstractFragmentPart
import io.antarescircuit.jabbah.base.richtext.RichTextParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull

/**
 * Pure-Kotlin JSON object builder for passing structured data to the web application on both JS and WasmJs.
 */
internal class JsonObj {
	private val map = LinkedHashMap<String, JsonElement>()

	infix fun String.to(value: String?) {
		map[this] = if (value == null) JsonNull else JsonPrimitive(value)
	}

	infix fun String.to(value: Boolean?) {
		map[this] = if (value == null) JsonNull else JsonPrimitive(value)
	}

	infix fun String.to(value: Int?) {
		map[this] = if (value == null) JsonNull else JsonPrimitive(value)
	}

	infix fun String.to(value: Long?) {
		map[this] = if (value == null) JsonNull else JsonPrimitive(value)
	}

	infix fun String.to(value: Double?) {
		map[this] = if (value == null) JsonNull else JsonPrimitive(value)
	}

	infix fun String.to(value: JsonElement?) {
		map[this] = value ?: JsonNull
	}

	fun putAny(key: String, value: Any?) {
		map[key] = toJsonElement(value)
	}

	operator fun set(key: String, value: JsonElement) {
		map[key] = value
	}

	operator fun set(key: String, value: String?) {
		map[key] = if (value == null) JsonNull else JsonPrimitive(value)
	}

	fun build(): JsonObject = JsonObject(map)
}

internal fun jObj(init: JsonObj.() -> Unit): JsonObject = JsonObj().apply(init).build()

internal fun jArr(items: List<JsonElement>): JsonArray = JsonArray(items)

internal fun jArrStr(items: List<String>): JsonArray = JsonArray(items.map { JsonPrimitive(it) })

internal fun jArrInt(items: List<Int>): JsonArray = JsonArray(items.map { JsonPrimitive(it) })

internal fun toJsonElement(value: Any?): JsonElement = when (value) {
	null -> JsonNull
	is JsonElement -> value
	is String -> JsonPrimitive(value)
	is Boolean -> JsonPrimitive(value)
	is Int -> JsonPrimitive(value)
	is Long -> JsonPrimitive(value)
	is Float -> JsonPrimitive(value)
	is Double -> JsonPrimitive(value)
	is Number -> JsonPrimitive(value.toDouble())
	is List<*> -> JsonArray(value.map { toJsonElement(it) })
	is Array<*> -> JsonArray(value.map { toJsonElement(it) })
	else -> JsonPrimitive(value.toString())
}

internal fun toJson(element: JsonElement): String = element.toString()

internal fun toJson(items: List<JsonObject>): String = JsonArray(items).toString()

internal fun parseJson(text: String): JsonElement = Json.parseToJsonElement(text)

internal fun jsonElementToKotlin(element: JsonElement): Any? = when (element) {
	is JsonNull -> null
	is JsonPrimitive -> when {
		element.isString -> element.content
		element.booleanOrNull != null -> element.boolean
		element.longOrNull != null -> {
			val l = element.long
			if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l.toDouble()
		}
		element.doubleOrNull != null -> element.double
		else -> element.content
	}
	is JsonArray -> element.map { jsonElementToKotlin(it) }
	is JsonObject -> element.mapValues { jsonElementToKotlin(it.value) }
}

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
