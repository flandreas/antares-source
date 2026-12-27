package io.antarescircuit.antares.view.output

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.antares.model.addressable.RAM
import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.edit.command.SourcingCommandManager
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.library.LibraryImpl
import io.antarescircuit.jabbah.graph.library.LibraryPersistenceService
import io.antarescircuit.jabbah.graph.library.LibraryService
import io.antarescircuit.jabbah.graph.ui.GraphDataViewController
import io.antarescircuit.jabbah.graphics.TestRasterImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VideoRamIntegrityTest {
    @Test
    fun shouldPostOncePerInvalidVideoRamOnlyWhenOpeningTheCircuit() {
        AntaresTestRule.configure()
        val originalFactory = DrawModule.rasterImageFactory
        val commands = SourcingCommandManager()
        val controller = GraphDataViewController(commands)
        controller.view = mock(MockMode.autofill)
        val issues = mutableListOf<IssueImpl>()
        val handler: (IssueImpl) -> Unit = { issues.add(it) }
        BaseModule.eventBus.register(IssueImpl::class, handler)
        try {
            DrawModule.rasterImageFactory = ::TestRasterImage
            val graph = MetaGraph.create(TranslatableText("Circuit"), AntaresGraphTypes.Digital)
            val view = graph.graph.graphView
            repeat(2) {
                view.add(VideoRamView(model = RAM(separateDataPorts = true)))
            }
            view.add(VideoRamView())
            val persistence = mock<LibraryPersistenceService>(MockMode.autofill)
            val library = object : LibraryImpl(TranslatableText("Library")) {
                override val libraryService = LibraryService(userLibraryPersisterProvider = { persistence })
            }
            val element = library.libraryService.addContainerLibraryElement(library, graph, library)

            val expected = view.checkIntegrity()
            assertEquals(2, expected.size)
            assertTrue(issues.isEmpty())

            controller.openAsSavable(element, "Open")
            assertNotNull(controller.metaGraph)
            assertEquals(expected.toList(), issues)

            commands.addSnapshot()
            assertTrue(controller.data!!.savable.save(controller))
            assertEquals(expected.toList(), issues)

            issues.clear()
            controller.openAsSavable(element, "Reopen")
            assertEquals(expected.toList(), issues)
        } finally {
            BaseModule.eventBus.unregister(IssueImpl::class, handler)
            DrawModule.rasterImageFactory = originalFactory
            controller.dispose()
        }
    }
}
