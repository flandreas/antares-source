package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.base.event.EventHandler
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.graph.TempFileLibraryTestRule
import io.antarescircuit.jabbah.graph.TestLibraryBuilder
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import kotlin.test.*


class LibraryServiceImportLibraryTest {

	private var libraryImportEventSent: Boolean = false

	private val libraryImportsHandler: EventHandler<LibraryImportsEvent> = { libraryImportEventSent = true }

	@BeforeTest
	fun setup() {
		GraphViewTestRule.configure()
		TempFileLibraryTestRule.configure()
		BaseModule.eventBus.register(LibraryImportsEvent::class, libraryImportsHandler)
		libraryImportEventSent = false
	}

	@AfterTest
	fun tearDown() {
		BaseModule.eventBus.unregister(libraryImportsHandler)
	}

	@Test
	fun shouldAddImportedLibrary() {
		TempFileLibraryTestRule.createAndEstablishCurrentLibrary("A")
		val libraryB = TempFileLibraryTestRule.createLibrary("B")

		LibraryModule.libraryHolder.library.libraryService.addImport(LibraryModule.libraryHolder.library, libraryB.uuid)

		assertTrue(LibraryModule.libraryHolder.library.importedLibraryIds.contains(libraryB.uuid))
		assertTrue(LibraryModule.libraryService.loadLibrary(LibraryModule.libraryHolder.library.identification, isSystem = false).importedLibraryIds.contains(libraryB.uuid))
		assertTrue(libraryImportEventSent)
	}

	@Test
	fun shouldRemoveImportedLibrary() {
		TempFileLibraryTestRule.createAndEstablishCurrentLibrary("C")
		val libraryD = TempFileLibraryTestRule.createLibrary("D")
		LibraryModule.libraryHolder.library.libraryService.addImport(LibraryModule.libraryHolder.library, libraryD.uuid)

		LibraryModule.libraryManagementService.removeImport(libraryD.uuid, emptySet())

		assertFalse(LibraryModule.libraryHolder.library.importedLibraryIds.contains(libraryD.uuid))
		assertFalse(LibraryModule.libraryService.loadLibrary(LibraryModule.libraryHolder.library.identification, isSystem = false).importedLibraryIds.contains(libraryD.uuid))
		assertTrue(libraryImportEventSent)
	}

	@Test
	fun shouldDetectLibraryReference() {
		val libraryE = TempFileLibraryTestRule.createLibrary("E")
		val builder = TestLibraryBuilder()
		builder.addInnerCustomComponent(libraryE)

		TempFileLibraryTestRule.createAndEstablishCurrentLibrary("F")
		LibraryModule.libraryHolder.library.libraryService.addImport(LibraryModule.libraryHolder.library, libraryE.uuid)

		builder.addOuterCustomComponent(LibraryModule.libraryHolder.library, innerLibrary = libraryE)

		// F contains a MetaGraph with a SubGraphVerticeRef E
		assertTrue(LibraryModule.libraryHolder.library.libraryService.evaluateLibraryReferences(LibraryModule.libraryHolder.library, libraryE).hasNonSystemReferences)
	}

	@Test
	fun shouldDisposeImportedLibrariesWithLibrary() {
		val libraryG = TempFileLibraryTestRule.createLibrary("G")
		TestLibraryBuilder().addInnerCustomComponent(libraryG)
		TempFileLibraryTestRule.createAndEstablishCurrentLibrary("H")
		val library = LibraryModule.libraryHolder.library
		library.libraryService.addImport(library, libraryG.uuid)
		val imported = library.expandedImports.libraries.single { it.uuid == libraryG.uuid }
		val element = imported.firstLocalItemOrNull { it is ContainerLibraryElement }!!

		library.dispose()

		// The imported instance was loaded for H only, so it is freed with H
		assertNull(element.library)
	}
}
