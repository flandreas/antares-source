package io.antarescircuit.jabbah.graph.view.vertice

import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.TestLibraryBuilder
import io.antarescircuit.jabbah.graph.container.PortViewComponent
import io.antarescircuit.jabbah.graph.library.ContainerLibraryElement
import io.antarescircuit.jabbah.graph.library.LibraryElement
import io.antarescircuit.jabbah.graph.library.LibraryImpl
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.MemoryLibraryPersistenceService
import io.antarescircuit.jabbah.graph.model.param.GraphParamTypeRegistry
import io.antarescircuit.jabbah.graph.model.param.GraphParamValue
import io.antarescircuit.jabbah.graph.model.param.LongValueGraphParamType
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.view.CompositeTestGraphViewBuilder
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.GraphViewServiceImpl
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import io.antarescircuit.jabbah.graph.view.TestGraphPortView
import io.antarescircuit.jabbah.io.StorableCloner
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

    /** A wire to a missing sub-circuit that is deleted leaves no connection behind once the circuit is back. */
    @Test
    fun shouldForgetConnectionOfDeletedWireToMissingSubCircuit() {
        val (inner, outer) = addBranchedOuter()
        whileMissing(inner, outer) { graphView ->
            wiresToMissing(graphView).forEach { graphView.remove(it) }
        }
        assertEquals(emptyList(), subCircuit(outer).getPorts().filter { it.net != null }.map { it.name })
        assertTrue(outer.storable!!.graph.graphView.graph!!.elements.none { it.designError != null })
    }

    /** A loose end of a wire to a missing sub-circuit that is moved away doesn't connect again once it is back. */
    @Test
    fun shouldForgetConnectionOfMovedWireEndAtMissingSubCircuit() {
        val (inner, outer) = addBranchedOuter()
        whileMissing(inner, outer) { graphView ->
            wiresToMissing(graphView).single().moveDestinationEndPoint(500.0, 500.0)
        }
        val graphView = outer.storable!!.graph.graphView
        assertTrue(subCircuit(outer).getPorts().none { it.net != null })
        assertEquals(Point2D(500.0, 500.0), graphView.getEdgeViews().single { it.destination == null }.polyline.getLastPoint())
    }

    /** Removing the branch next to a wire to a missing sub-circuit joins the wires, which keep the connection. */
    @Test
    fun shouldKeepConnectionOfJoinedWireToMissingSubCircuit() {
        val (inner, outer) = addBranchedOuter()
        whileMissing(inner, outer) { graphView ->
            GraphViewServiceImpl().delete(listOf(graphView.getEdgeViews().single { it.destination?.connectableView is TestControlVerticeView }), graphView)
        }
        val graphView = outer.storable!!.graph.graphView
        val edge = graphView.getEdgeViews().single()
        assertEquals(subCircuitView(graphView), edge.destination?.connectableView)
        assertEquals("I", edge.destination?.port?.name)
        assertTrue(graphView.getEdgeViews().none { it.hasBrokenPortRef })
    }

    /** A pin that a circuit lost is not connected again when a pin with its ID is back: it may be a new one. */
    @Test
    fun shouldDropConnectionsOfRemovedPin() {
        val library = LibraryModule.libraryHolder.library
        val service = LibraryModule.libraryService
        val builder = TestLibraryBuilder()
        val inner = library.getContainerLibraryElement(builder.addInnerCustomComponent(library).uuid)!!
        val outer = library.getContainerLibraryElement(builder.addOuterCustomComponent(library).uuid)!!
        val original = StorableCloner.clone(inner.storable!!)

        val withoutOutput = StorableCloner.clone(original)
        withoutOutput.containerDrawing.remove(withoutOutput.containerDrawing.drawables.single { (it as? PortViewComponent)?.portView?.port?.name == "O" })
        service.updateContainerLibraryElement(library, withoutOutput, inner)
        service.loadMetaGraph(library, outer)
        assertEquals(listOf("I"), subCircuit(outer).getPorts().map { it.name })
        service.updateContainerLibraryElement(library, outer.storable!!, outer)

        service.updateContainerLibraryElement(library, original, inner)
        service.loadMetaGraph(library, outer)
        assertEquals(listOf("I"), subCircuit(outer).getPorts().filter { it.net != null }.map { it.name })
        assertTrue(outer.storable!!.graph.graphView.getEdgeViews().none { it.hasBrokenPortRef })
    }

    /**
     * Adds a circuit with an input wired to a junction, which is wired to the input of a sub-circuit and a control.
     * @return the sub-circuit's and the circuit's elements
     */
    private fun addBranchedOuter(): Pair<ContainerLibraryElement, ContainerLibraryElement> {
        val library = LibraryModule.libraryHolder.library
        val service = LibraryModule.libraryService
        val inner = library.getContainerLibraryElement(TestLibraryBuilder().addInnerCustomComponent(library).uuid)!!
        val b = CompositeTestGraphViewBuilder("Branched")
        val sub = (library.get(TestLibraryBuilder.INNER_CUSTOM_COMP) as LibraryElement).getNewInstance<SubGraphVerticeRef>() as SubGraphVerticeViewImpl
        b.graphView.add(sub)
        val input = TestGraphPortView.input<Boolean>("I")
        b.graphView.add(input)
        b.split(b.connect(input, sub), 0, Point2D(20.0, 20.0), b.addVerticeView(TestControlVerticeView()))
        return inner to service.addContainerLibraryElement(library, b.buildMetaGraph(b.graphView), library)
    }

    /** Removes [inner], loads [outer], lets [edit] change it and saves it, then adds [inner] again and reloads [outer]. */
    private fun whileMissing(inner: ContainerLibraryElement, outer: ContainerLibraryElement, edit: (GraphView) -> Unit) {
        val library = LibraryModule.libraryHolder.library
        val service = LibraryModule.libraryService
        val innerMetaGraph = inner.storable!!
        service.removeLibraryItem(library, inner)
        service.loadMetaGraph(library, outer)
        assertTrue(subCircuit(outer).isBroken)
        edit(outer.storable!!.graph.graphView)
        service.updateContainerLibraryElement(library, outer.storable!!, outer)

        service.addContainerLibraryElement(library, innerMetaGraph, library)
        service.loadMetaGraph(library, outer)
        assertFalse(subCircuit(outer).isBroken)
    }

    private fun subCircuitView(graphView: GraphView): SubGraphVerticeView<*> =
        graphView.getDrawables { it is SubGraphVerticeView }.single() as SubGraphVerticeView<*>

    /** The wires to the sub-circuit, which end open while its circuit is missing. */
    private fun wiresToMissing(graphView: GraphView): List<EdgeView<*>> = graphView.getEdgeViews().filter { it.destination == null }

    private fun subCircuit(element: ContainerLibraryElement): SubGraphVerticeRef =
        element.storable!!.graph.graphView.graph!!.elements.filterIsInstance<SubGraphVerticeRef>().single()
}
