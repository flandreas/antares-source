package io.antarescircuit.jabbah.execution.scheduler

import kotlin.random.Random
import kotlin.test.*

class LongKeyMapTest {

	@Test
	fun shouldBehaveLikeHashMapForRandomOperations() {
		val map = LongKeyMap<String>()
		val expected = HashMap<Long, String>()
		val random = Random(42)
		repeat(100_000) {
			// Few distinct keys, many of them colliding, so the map grows, probes and closes gaps
			val key = random.nextLong(0, 400) * 64 - 1000
			when (random.nextInt(3)) {
				0 -> { map[key] = "v$it"; expected[key] = "v$it" }
				1 -> assertEquals(expected.remove(key), map.remove(key))
				else -> assertEquals(expected[key], map[key])
			}
			assertEquals(expected.size, map.size)
		}
		expected.forEach { (key, value) -> assertEquals(value, map[key]) }
		val values = mutableListOf<String>()
		map.forEachValue { values.add(it) }
		assertEquals(expected.values.sorted(), values.sorted())
	}

	@Test
	fun shouldForgetAllEntriesWhenCleared() {
		val map = LongKeyMap<String>()
		map[1] = "a"
		map[Long.MIN_VALUE] = "b"

		map.clear()

		assertEquals(0, map.size)
		assertNull(map[1])
		assertNull(map[Long.MIN_VALUE])
	}
}
