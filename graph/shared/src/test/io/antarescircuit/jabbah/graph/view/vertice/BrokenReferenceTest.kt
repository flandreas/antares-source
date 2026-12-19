package io.antarescircuit.jabbah.graph.view.vertice

import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.TestLibraryBuilder
import io.antarescircuit.jabbah.graph.library.ContainerLibraryElement
import io.antarescircuit.jabbah.graph.library.LibraryImpl
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.MemoryLibraryPersistenceService
import io.antarescircuit.jabbah.graph.model.param.GraphParamTypeRegistry
import io.antarescircuit.jabbah.graph.model.param.GraphParamValue
import io.antarescircuit.jabbah.graph.model.param.LongValueGraphParamType
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrokenReferenceTest {

    @BeforeTest
    fun setup() {
        GraphViewTestRule.configure()
        LibraryModule.userLibraryPersistenceService = MemoryLibraryPersistenceService()
        LibraryModule.libraryHolder.l = LibraryImpl(TranslatableText("test"))

        GraphParamTypeRegistry.clear()
        GraphParamTypeRegistry.register(LongValueGraphParamType.name) { LongValueGraphParamType }
    }

    @Test
    fun shouldLoadMetaGraphWithBrokenReference() {
        val library = LibraryModule.libraryHolder.library
        val builder = TestLibraryBuilder()
        val inner = builder.addInnerCustomComponent(library)
        val graphParamValue = GraphParamValue.create("P", LongValueGraphParamType, LongValueImpl(42L), null)
        val outer = builder.addOuterCustomComponent(library, paramValue = graphParamValue)

        LibraryModule.libraryService.removeLibraryItem(library, library.getContainerLibraryElement(inner.uuid)!!)
        val outerCle = library.getContainerLibraryElement(outer.uuid)!!
        LibraryModule.libraryService.loadMetaGraph(library, outerCle)

        val metaGraph = outerCle.storable!!
        val vv = metaGraph.graph.graphView.getDrawables { it is SubGraphVerticeView }.first()

        assertTrue((vv.model as SubGraphVerticeRef).isBroken)
    }

    /** Saving a circuit while a sub-circuit is missing keeps its wires, so they connect again once it is back. */
    @Test
    fun shouldKeepConnectionsOfMissingSubCircuitWhenSaving() {
        val library = LibraryModule.libraryHolder.library
        val service = LibraryModule.libraryService
        val builder = TestLibraryBuilder()
        val inner = builder.addInnerCustomComponent(library)
        val outer = library.getContainerLibraryElement(builder.addOuterCustomComponent(library).uuid)!!

        service.removeLibraryItem(library, library.getContainerLibraryElement(inner.uuid)!!)
        service.loadMetaGraph(library, outer)
        assertTrue(subCircuit(outer).isBroken)
        service.updateContainerLibraryElement(library, outer.storable!!, outer)

        service.addContainerLibraryElement(library, inner, library)
        service.loadMetaGraph(library, outer)
        val subCircuit = subCircuit(outer)
        assertFalse(subCircuit.isBroken)
        assertEquals(2, subCircuit.getPorts().count { it.net != null })
        val graphView = outer.storable!!.graph.graphView
        assertTrue(graphView.getEdgeViews().all { it.isFullyConnected && !it.hasBrokenPortRef })
        assertTrue(graphView.graph!!.elements.none { it.designError != null })
    }

    /** A removed sub-circuit whose circuit is missing leaves no connections to it behind. */
    @Test
    fun shouldForgetConnectionsOfRemovedMissingSubCircuit() {
        val library = LibraryModule.libraryHolder.library
        val service = LibraryModule.libraryService
        val builder = TestLibraryBuilder()
        val inner = builder.addInnerCustomComponent(library)
        val outer = library.getContainerLibraryElement(builder.addOuterCustomComponent(library).uuid)!!

        service.removeLibraryItem(library, library.getContainerLibraryElement(inner.uuid)!!)
        service.loadMetaGraph(library, outer)
        val graphView = outer.storable!!.graph.graphView
        graphView.remove(graphView.getDrawables { it is SubGraphVerticeView }.first())
        service.updateContainerLibraryElement(library, outer.storable!!, outer)

        service.loadMetaGraph(library, outer)
        assertNull(outer.storable!!.graph.graphView.graph!!.elements.firstOrNull { it.designError != null })
    }

    private fun subCircuit(element: ContainerLibraryElement): SubGraphVerticeRef =
        element.storable!!.graph.graphView.graph!!.elements.filterIsInstance<SubGraphVerticeRef>().single()
}
