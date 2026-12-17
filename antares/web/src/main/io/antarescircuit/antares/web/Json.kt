package io.antarescircuit.antares.web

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
 * A name as the user typed it. The desktop renders markup in names (e.g. "_" starts a subscript), but the web shows
 * names as plain text, where stripping the markup would drop characters ("Parent_v2" would read "Parent2").
 */
internal fun displayName(text: String?): String = text ?: ""
