package io.antarescircuit.jabbah.base

import io.antarescircuit.jabbah.base.text.PropertiesFileParser
import io.antarescircuit.jabbah.base.util.JsGlobal

interface TranslationServiceJs {
	fun load(name: String, onLoaded: (Map<String, String>) -> Unit)
}

/**
 * Loads translations as a properties file from the server, parses the entries,
 * and returns the translations as key-value map.
 */
class TranslationServiceJsImpl(
	private val baseUrl: String
) : TranslationServiceJs {

	companion object {
		private val LOG by logger(TranslationServiceJsImpl::class)
	}

	override fun load(name: String, onLoaded: (Map<String, String>) -> Unit) {
		val lang = System.currentLanguage().code
		val url = "$baseUrl/translation/$name/$lang"
		JsGlobal.fetchText(
			url,
			onSuccess = { onLoaded(PropertiesFileParser.parse(it)) },
			onError = { err ->
				LOG.error("Error while loading translations from $url: $err")
				onLoaded(emptyMap())
			},
		)
	}
}
