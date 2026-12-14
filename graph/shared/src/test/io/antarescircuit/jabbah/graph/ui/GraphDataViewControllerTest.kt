package io.antarescircuit.jabbah.graph.ui

import io.antarescircuit.jabbah.app.ApplicationData
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.edit.model.ComponentMessage
import io.antarescircuit.jabbah.edit.model.ComponentMessageType
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.library.*
import io.antarescircuit.jabbah.graph.project.ProjectImpl
import io.antarescircuit.jabbah.graph.project.ProjectManagementService
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import kotlin.test.*

class GraphDataViewControllerTest {
    private val bus = EventBusImpl()
    private val messages = mutableListOf<ComponentMessage>()
    private lateinit var controller: GraphDataViewController
    private lateinit var holder: LibraryHolder
    private lateinit var project: ProjectImpl
    private lateinit var element: ContainerLibraryElement

    @BeforeTest
    fun setup() {
        GraphViewTestRule.configure()
        bus.register(ComponentMessage::class) { messages.add(it) }
        controller = GraphDataViewController(eventBus = bus)
        project = ProjectImpl("Original", "")
        holder = LibraryHolderImpl(project, bus)
        element = ContainerLibraryElement(initialName = TranslatableText("Circuit"), eventBus = bus)
        element.bindTo(project)
        project.add(element)
        controller.data = ApplicationData(MetaGraph(), LibrarySavable(element, bus), bus)
    }

    @Test
    fun shouldKeepProjectAndCircuitWhenSwitchingDuringSimulation() {
        val original = controller.data
        controller.isSavable = false
        val projects = ProjectManagementService(libraryHolder = holder, eventBus = bus)
        val libraries = LibraryManagementService(libraryHolder = holder, eventBus = bus)

        projects.open(ProjectImpl("Replacement", ""))
        libraries.open(LibraryImpl("Other"))

        assertSame(project, holder.l)
        assertSame(project, element.library)
        assertSame(original, controller.data)
        assertEquals(2, messages.size)
        assertTrue(messages.all { it.messageKey == "graph.action.cannotSwitchWhileExecuting.msg" })
    }

    @Test
    fun shouldClearDisposedCircuitWhenReplacementCircuitDoesNotOpen() {
        val replacement = ProjectImpl("Replacement", "")
        replacement.defaultElementUUID = MetaGraph().uuid
        ProjectManagementService(libraryHolder = holder, eventBus = bus).open(replacement)

        assertSame(replacement, holder.l)
        assertNull(element.library)
        assertNull(controller.data)
    }

    @Test
    fun shouldReportFailedSaveWithoutReplacingDataWhenElementIsDetached() {
        val original = controller.data!!
        project.dispose()

        assertFalse(original.savable.save(controller))
        assertSame(original, controller.data)
        assertEquals(ComponentMessageType.Error, messages.single().type)
    }
}
