package io.antarescircuit.jabbah.base

import kotlin.js.Promise

/** Legacy JS-only helper used by `AbstractAntaresAppJs`. */
fun Translations.addBundleAsync(name: String): Promise<Unit>? {
	if (hasBundle(name)) return null
	return Promise { resolve, _ ->
		loadBundle(name) { resolve(Unit) }
	}
}
