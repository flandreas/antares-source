package io.antarescircuit.jabbah.graph.view.connect

import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.Modifier
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.VirtualCanvas
import io.antarescircuit.jabbah.edit.select.MoveCommand
import io.antarescircuit.jabbah.graph.health.GraphViewConsistencyCheck
import io.antarescircuit.jabbah.graph.view.AbstractGraphViewEditingTest
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.test.*

/** Exercise the actual editor listener, without supplying any native CLICKED events. */
class ReleaseClickConnectorIntegrationTest : AbstractGraphViewEditingTest() {

	private val canvas: VirtualCanvas

	init {
		editor.active = false
		canvas = VirtualCanvas(view).apply { hasFocus = true }
		CurrentConnectMethod.defaultMethod = ConnectMethod.SetPoints
	}

	override fun setupCircuit() {
		builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v1", 100, 100))
		builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v2", 200, 100))
		builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v3", 200, 200))
	}

	private fun clickWithMovement(x: Int, y: Int, count: Int = 1, modifiers: Int = 0) {
		canvas.moveMouseTo(x, y, modifiers)
		canvas.pressMouseAt(x, y, modifiers, clickCount = count)
		canvas.dragMouseTo(x + 1, y, modifiers)
		canvas.releaseMouseAt(x + 1, y, modifiers)
	}

    private fun doubleClickWithoutMoving(x: Int, y: Int) {
        canvas.moveMouseTo(x, y)
        for (count in 1..2) {
            canvas.pressMouseAt(x, y, clickCount = count)
            canvas.releaseMouseAt(x, y)
        }
    }

    @Test
    fun shouldKeepSingleOpenEndpointWhenStartingAtEitherPort() {
        for (startX in listOf(130, 190)) {
            clickWithMovement(startX, 100)
            doubleClickWithoutMoving(160, 100)

            val edge = view.drawing.getEdgeViews().single()
            assertEquals(2, edge.segmentPointCount)
            assertEquals(Point2D(160, 100), edge.getSegmentPoint(if (startX == 130) 1 else 0))
            editor.commandManager.undo()
            assertTrue(view.drawing.getEdgeViews().isEmpty())
        }
    }

    @Test
    fun shouldKeepOneOpenEndpointAndTheBendWhenReplayingBranch() {
        builder.connect(builder.graphView.getVerticeView("v1")!!, builder.graphView.getVerticeView("v2")!!)
        editor.commandManager.reset()
        clickWithMovement(150, 100, modifiers = Modifier.Alt.mask)
        clickWithMovement(150, 160)
        doubleClickWithoutMoving(230, 160)

        fun assertBranch() {
            val branch = view.drawing.getEdgeViews().single { it.destination == null }
            assertEquals(
                listOf(Point2D(150, 100), Point2D(150, 160), Point2D(230, 160)),
                branch.polyline.getPoints(0, branch.segmentPointCount).toList(),
            )
            GraphViewConsistencyCheck.execute(view.drawing)
        }

        assertBranch()
        editor.commandManager.undo()
        assertEquals(1, view.drawing.getEdgeViews().size)
        editor.commandManager.redo()
        assertBranch()
    }

	@Test
	fun shouldStartAddPointsAndCompleteAtInputDespiteMovement() {
		clickWithMovement(130, 100)
		assertEquals(1, view.drawing.getEdgeViews().size)
		val connector = GraphViewModule.outputToInputOrEdgeConnector
		assertNotNull(connector.adjustment)

		clickWithMovement(150, 160)
		assertEquals(2, connector.adjustment!!.model.size)
		clickWithMovement(190, 100)

		assertNull(connector.adjustment)
		val edge = view.drawing.getEdgeViews().single()
		assertNotNull(edge.origin)
		assertNotNull(edge.destination)
		GraphViewConsistencyCheck.execute(view.drawing)
	}

	@Test
	fun shouldStartAtInputAndCompleteAtOutputDespiteMovement() {
		clickWithMovement(190, 100)
		assertNotNull(GraphViewModule.inputToOutputOrEdgeConnector.adjustment)
		clickWithMovement(130, 100)

		assertNull(GraphViewModule.inputToOutputOrEdgeConnector.adjustment)
		val edge = view.drawing.getEdgeViews().single()
		assertNotNull(edge.origin)
		assertNotNull(edge.destination)
		GraphViewConsistencyCheck.execute(view.drawing)
	}

	@Test
	fun shouldCompleteOpenWireOnSecondReleaseOfDoubleClick() {
		clickWithMovement(130, 100)
		clickWithMovement(170, 200)
		clickWithMovement(170, 200, count = 2)

		assertNull(GraphViewModule.outputToInputOrEdgeConnector.adjustment)
		val edge = view.drawing.getEdgeViews().single()
		assertNotNull(edge.origin)
		assertNull(edge.destination)
		GraphViewConsistencyCheck.execute(view.drawing)
	}

	@Test
	fun shouldBranchFromWireDespiteMovement() {
		builder.connect(builder.graphView.getVerticeView("v1")!!, builder.graphView.getVerticeView("v2")!!)
		clickWithMovement(150, 100, modifiers = Modifier.Alt.mask)
		assertNotNull(GraphViewModule.edgeToPortOrEdgeConnector.adjustment)
		clickWithMovement(190, 200)

		assertNull(GraphViewModule.edgeToPortOrEdgeConnector.adjustment)
		assertEquals(3, view.drawing.getEdgeViews().size)
		GraphViewConsistencyCheck.execute(view.drawing)
	}

	@Test
	fun shouldKeepAutoLayoutDraggingWorking() {
		CurrentConnectMethod.defaultMethod = ConnectMethod.AutoLayout
		canvas.moveMouseTo(130, 100)
		canvas.pressMouseAt(130, 100)
		canvas.dragMouseTo(190, 100)
		canvas.releaseMouseAt(190, 100)

		val edge = view.drawing.getEdgeViews().single()
		assertNotNull(edge.origin)
		assertNotNull(edge.destination)
		GraphViewConsistencyCheck.execute(view.drawing)
	}

    @Test
    fun shouldReplayWireAfterCancellingTwoRejectedConnections() {
        builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v4", 100, 300))
        builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v5", 200, 300))
        editor.commandManager.reset()
        for (x in listOf(130, 230)) {
            clickWithMovement(x, 100)
            clickWithMovement(230, 200)
            driver.pressKey(KeyEvent.VK_ESCAPE)
            assertTrue(view.drawing.getEdgeViews().isEmpty())
            assertFalse(editor.commandManager.canUndo())
        }

        clickWithMovement(190, 300)
        clickWithMovement(130, 300)
        val wire = view.drawing.getEdgeViews().single()
        val origin = assertNotNull(wire.origin).asReference
        val destination = assertNotNull(wire.destination).asReference

        // Undoing a move restores the snapshot and replays the wire creation transaction.
        val vertex = view.drawing.getVerticeView("v1")!!
        editor.commandManager.execute(MoveCommand(editor, listOf(vertex.id), Point2D(10, 0)))
        editor.commandManager.undo()
        val replayed = view.drawing.getEdgeViews().single()
        assertNotSame(wire, replayed)
        assertEquals(wire.id, replayed.id)
        assertEquals(origin, replayed.origin?.asReference)
        assertEquals(destination, replayed.destination?.asReference)
        GraphViewConsistencyCheck.execute(view.drawing)
        editor.commandManager.redo()
        assertEquals(wire.id, view.drawing.getEdgeViews().single().id)
        GraphViewConsistencyCheck.execute(view.drawing)
    }

    @Test
    fun shouldContinueBranchAfterClickingIncompatibleOutput() {
        builder.connect(builder.graphView.getVerticeView("v1")!!, builder.graphView.getVerticeView("v2")!!)
        clickWithMovement(150, 100, modifiers = Modifier.Alt.mask)
        clickWithMovement(230, 200)
        clickWithMovement(150, 170)
        clickWithMovement(190, 200)

        assertNull(GraphViewModule.edgeToPortOrEdgeConnector.adjustment)
        assertFalse(editor.commandManager.isInTransaction)
        assertEquals(3, view.drawing.getEdgeViews().size)
        GraphViewConsistencyCheck.execute(view.drawing)
    }
}
