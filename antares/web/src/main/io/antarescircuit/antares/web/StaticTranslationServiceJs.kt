package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.Language
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.TranslationServiceJs
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.text.PropertiesFileParser
import io.antarescircuit.jabbah.base.util.JsGlobal

/**
 * Loads translation bundles as static `<name>_<lang>.properties` files below `<baseUrl>/translations`: the English
 * bundle, overridden by the current language's.
 */
class StaticTranslationServiceJs(private val baseUrl: String) : TranslationServiceJs {

	companion object {
		private val LOG by logger(StaticTranslationServiceJs::class)
	}

	private class Pending {
		var result: Map<String, String>? = null
		val waiters = mutableListOf<(Map<String, String>) -> Unit>()
	}

	private val requests = mutableMapOf<String, Pending>()

	/** The English texts of all loaded bundles, e.g. to find components by their English names in another language. */
	private val english = mutableMapOf<String, String>()

	/** The English text of [key], if a loaded bundle has one. */
	fun englishString(key: String): String? = english[key]

	/** Loads each bundle only once, so bundles can be prefetched in parallel and applied in order later. */
	override fun load(name: String, onLoaded: (Map<String, String>) -> Unit) {
		val existing = requests[name]
		if (existing != null) {
			val done = existing.result
			if (done != null) onLoaded(done) else existing.waiters.add(onLoaded)
			return
		}
		val pending = Pending()
		pending.waiters.add(onLoaded)
		requests[name] = pending
		// Like Java resource bundles, other languages fall back to English for keys they don't translate
		val languages = listOf(Language.English, System.currentLanguage()).distinct()
		val loaded = arrayOfNulls<Map<String, String>>(languages.size)
		var remaining = languages.size
		languages.forEachIndexed { index, language ->
			fetchBundle("$baseUrl/translations/${name}_${language.code}.properties") { map ->
				loaded[index] = map
				if (language == Language.English) english.putAll(map)
				if (--remaining == 0) complete(pending, loaded.fold(emptyMap()) { all, map -> all + map!! })
			}
		}
	}

	/** Fetches and parses one bundle; failures yield an empty map, as every waiter must be completed. */
	private fun fetchBundle(url: String, onLoaded: (Map<String, String>) -> Unit) {
		JsGlobal.fetchText(
			url,
			onSuccess = { text ->
				val map = try {
					PropertiesFileParser.parse(text)
				} catch (e: Throwable) {
					LOG.error("Could not parse translations from $url: ${e.message}")
					emptyMap()
				}
				onLoaded(map)
			},
			onError = { err ->
				LOG.error("Could not load translations from $url: $err")
				onLoaded(emptyMap())
			},
		)
	}

	private fun complete(pending: Pending, map: Map<String, String>) {
		pending.result = map
		val waiters = pending.waiters.toList()
		pending.waiters.clear()
		waiters.forEach { it(map) }
	}
}
