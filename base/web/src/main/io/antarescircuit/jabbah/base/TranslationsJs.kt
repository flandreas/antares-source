package io.antarescircuit.jabbah.base

import io.antarescircuit.jabbah.base.module.BaseModuleJs

/**
 * Implements [Translations] for web targets (JS and WasmJs).
 */
actual object Translations {

	private val LOG by logger(Translations::class)

	private val map = mutableMapOf<String, String>()

	private val requestedBundleNames = mutableListOf<String>()

	private val loadedBundleNames = mutableListOf<String>()

	actual var language: Language
		get() = System.currentLanguage()
		set(@Suppress("UNUSED_PARAMETER") value) {
			throw NotImplementedError()
		}

	actual val bundleNames: Set<String> get() = loadedBundleNames.toSet()

	actual fun withAnyKey() {}

	actual fun addBundle(name: String) {
		loadBundle(name) {}
	}

	fun loadBundle(name: String, onDone: () -> Unit): Boolean {
		if (!hasBundle(name)) {
			LOG.trace("Adding translation bundle '$name'")
			requestedBundleNames.add(name)
			BaseModuleJs.translationService.load(name) { translation ->
				translation.forEach { addKey(it.key, it.value) }
				loadedBundleNames.add(name)
				onDone()
			}
			return true
		}
		onDone()
		return false
	}

	actual fun hasBundle(name: String): Boolean =
		loadedBundleNames.contains(name)

	actual fun hasAllBundles(): Boolean = requestedBundleNames.all { loadedBundleNames.contains(it) }

	actual fun addKey(key: String, value: String) {
		map[key] = value
	}

	actual fun getString(key: String, vararg params: Any): String {
		// A missing translation still shows its parameters, such as an error message
		var value = map[key] ?: return if (params.isEmpty()) key else "$key: ${params.joinToString()}"
		params.forEachIndexed { index, param ->
			value = value.replace("{$index}", "$param")
		}
		// Like MessageFormat on the JVM, which unescapes doubled single quotes (e.g. "doesn''t")
		return value.replace("''", "'")
	}

	actual fun getOptionalString(key: String): String? = map[key]
}
