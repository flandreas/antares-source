package io.antarescircuit.jabbah.base

import kotlin.reflect.KClass

private var nextIdentityHashCode = 1

internal actual fun platformIdentityHashCode(obj: Any): Int {
	if (obj is HasIdentityHash) {
		var h = obj.cachedIdentityHash
		if (h == 0) {
			h = nextIdentityHashCode++
			obj.cachedIdentityHash = h
		}
		return h
	}
	return 0
}

internal actual fun <T : Any> platformInstantiate(clazz: KClass<T>): T {
	throw UnsupportedOperationException(
		"Reflective System.instantiate(${clazz.simpleName}) is unavailable on Kotlin/Wasm; register a factory lambda instead."
	)
}
