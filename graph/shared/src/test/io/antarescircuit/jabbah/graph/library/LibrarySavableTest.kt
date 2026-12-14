package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.base.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LibrarySavableTest {
    @Test
    fun shouldMatchAttachedElementsByUuidInHashSetsAndKeepDetachedInstancesDistinct() {
        GraphLibraryTestRule.configure()
        val library = LibraryImpl("Library")
        fun savable() = LibrarySavable(ContainerLibraryElement(UUID("circuit")).apply { bindTo(library) })

        val first = savable()
        val second = savable()
        val savables = hashSetOf(first)
        assertEquals(first, second)
        assertTrue(second in savables)

        first.element.dispose()
        assertEquals(first, first)
        assertTrue(first in savables)
        assertNotEquals(first, second)
        assertNotEquals(second, first)
    }
}
