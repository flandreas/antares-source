package io.antarescircuit.jabbah.execution.scheduler

/**
 * A hash map from [Long] keys to values that does not box its keys, using open addressing with linear probing.
 * Looking up simulation times this way avoids allocating a [Long] for every scheduling request.
 */
internal class LongKeyMap<V : Any> {

	private var keys = LongArray(INITIAL_CAPACITY)
	private var values = arrayOfNulls<Any>(INITIAL_CAPACITY)
	private var mask = INITIAL_CAPACITY - 1

	/** The number of entries. */
	var size: Int = 0
		private set

	operator fun get(key: Long): V? {
		var i = indexOf(key)
		while (true) {
			val value = values[i] ?: return null
			if (keys[i] == key) {
				@Suppress("UNCHECKED_CAST")
				return value as V
			}
			i = (i + 1) and mask
		}
	}

	operator fun set(key: Long, value: V) {
		var i = indexOf(key)
		while (true) {
			if (values[i] == null) {
				keys[i] = key
				values[i] = value
				size++
				if (size * 4 > values.size * 3) grow()
				return
			}
			if (keys[i] == key) {
				values[i] = value
				return
			}
			i = (i + 1) and mask
		}
	}

	fun remove(key: Long): V? {
		var i = indexOf(key)
		while (true) {
			val value = values[i] ?: return null
			if (keys[i] == key) {
				closeGap(i)
				size--
				@Suppress("UNCHECKED_CAST")
				return value as V
			}
			i = (i + 1) and mask
		}
	}

	fun clear() {
		values.fill(null)
		size = 0
	}

	/** Calls [action] for every value. [action] must not change this map. */
	fun forEachValue(action: (V) -> Unit) {
		for (value in values) {
			@Suppress("UNCHECKED_CAST")
			if (value != null) action(value as V)
		}
	}

	/** Moves later entries of the probe sequence into the freed slot [index], so lookups need no tombstones. */
	private fun closeGap(index: Int) {
		var gap = index
		var i = index
		while (true) {
			i = (i + 1) and mask
			val value = values[i] ?: break
			val home = indexOf(keys[i])
			val reachableWithoutGap = if (gap <= i) home in (gap + 1)..i else home > gap || home <= i
			if (!reachableWithoutGap) {
				keys[gap] = keys[i]
				values[gap] = value
				gap = i
			}
		}
		values[gap] = null
	}

	private fun grow() {
		val oldKeys = keys
		val oldValues = values
		keys = LongArray(oldKeys.size * 2)
		values = arrayOfNulls(oldValues.size * 2)
		mask = values.size - 1
		size = 0
		for (i in oldValues.indices) {
			val value = oldValues[i]
			@Suppress("UNCHECKED_CAST")
			if (value != null) set(oldKeys[i], value as V)
		}
	}

	private fun indexOf(key: Long): Int {
		// 32-bit integer mixing avoids 64-bit BigInt multiplication in Kotlin/JS while keeping good distribution.
		val folded = key.toInt() xor (key ushr 32).toInt()
		val hash = folded * -1640531527
		return (hash xor (hash ushr 16)) and mask
	}

	private companion object {
		const val INITIAL_CAPACITY = 64
	}
}
