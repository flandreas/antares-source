package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.TranslationServiceJs
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.text.PropertiesFileParser
import io.antarescircuit.jabbah.base.util.JsGlobal

/** Loads translation bundles as static `<name>_<lang>.properties` files below `<baseUrl>/translations`. */
class StaticTranslationServiceJs(private val baseUrl: String) : TranslationServiceJs {

	companion object {
		private val LOG by logger(StaticTranslationServiceJs::class)
	}

	private class Pending {
		var result: Map<String, String>? = null
		val waiters = mutableListOf<(Map<String, String>) -> Unit>()
	}

	private val requests = mutableMapOf<String, Pending>()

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
		val url = "$baseUrl/translations/${name}_${System.currentLanguage().code}.properties"
		JsGlobal.fetchText(
			url,
			onSuccess = { text ->
				// Every waiter must be completed, or startup waits forever
				val map = try {
					PropertiesFileParser.parse(text)
				} catch (e: Throwable) {
					LOG.error("Could not parse translations from $url: ${e.message}")
					emptyMap()
				}
				complete(pending, map)
			},
			onError = { err ->
				LOG.error("Could not load translations from $url: $err")
				complete(pending, emptyMap())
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
