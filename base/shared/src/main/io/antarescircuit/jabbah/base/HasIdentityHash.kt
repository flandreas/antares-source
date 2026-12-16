package io.antarescircuit.jabbah.base

/**
 * Provides a cached per-instance identity hash slot for platforms without a native
 * `System.identityHashCode` (Kotlin/Wasm), keeping identity-keyed maps O(1) even for
 * classes that override `hashCode()` based on mutable fields.
 */
interface HasIdentityHash {
	var cachedIdentityHash: Int
}
