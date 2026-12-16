package io.antarescircuit.jabbah.base

/**
 * Headless in-memory [Translations] implementation for WasmJs.
 */
actual object Translations {

	private val map = mutableMapOf<String, String>()
	private val loadedBundleNames = mutableSetOf<String>()

	actual var language: Language
		get() = System.currentLanguage()
		set(@Suppress("UNUSED_PARAMETER") value) {
			throw NotImplementedError()
		}

	actual val bundleNames: Set<String> get() = loadedBundleNames.toSet()

	actual fun withAnyKey() {}

	actual fun addBundle(name: String) {
		loadedBundleNames.add(name)
	}

	actual fun hasBundle(name: String): Boolean = loadedBundleNames.contains(name)

	actual fun hasAllBundles(): Boolean = true

	actual fun addKey(key: String, value: String) {
		map[key] = value
	}

	actual fun getString(key: String, vararg params: Any): String {
		var value = map.getOrElse(key) { key }
		params.forEachIndexed { index, param ->
			value = value.replace("{$index}", "$param")
		}
		return value.replace("''", "'")
	}

	actual fun getOptionalString(key: String): String? = map[key]
}
