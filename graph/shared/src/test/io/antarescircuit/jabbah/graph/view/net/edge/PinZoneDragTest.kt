package io.antarescircuit.jabbah.graph.view.net.edge

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.view.AbstractGraphViewEditingTest
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.connect.ConnectMethod
import io.antarescircuit.jabbah.graph.view.connect.CurrentConnectMethod
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** Presses and drags next to a connected pin, with a junction two grid steps from it. */
class PinZoneDragTest : AbstractGraphViewEditingTest() {

	private lateinit var vv1: TestVerticeView
	private lateinit var pin: Point2D

	override fun setupCircuit() {
		vv1 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("vv1", 100, 100))
		val vv2 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("vv2", 300, 100))
		val vv3 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("vv3", 300, 200))
		val ev: EdgeView<Boolean> = builder.connect(vv1, vv2)
		pin = vv1.getPortConnectionPoint(vv1.model.getOutput<Boolean>())
		builder.split(ev, 0, Point2D(pin.x + 14, pin.y), vv3)
	}

	private fun drag(from: Point2D, to: Point2D) {
		driver.mouseMoveTo(from.xInt, from.yInt)
		driver.pressMouseAt(from.xInt, from.yInt)
		driver.dragMouseTo((from.xInt + to.xInt) / 2, (from.yInt + to.yInt) / 2)
		driver.dragMouseTo(to.xInt, to.yInt)
		driver.releaseMouseAt(to.xInt, to.yInt)
	}

	@Test
	fun shouldMoveJunctionNextToPin() {
		val junction = builder.graphView.getNodeViews().single()
		val before = junction.location
		val edges = builder.graphView.getEdgeViews().size

		drag(before, before.add(7.0, 42.0))

		assertNotEquals(before, junction.location)
		assertEquals(edges, builder.graphView.getEdgeViews().size)
	}

	/** On the pin and on its wire next to it, a drag doesn't start a new wire when the wire is selected with more. */
	@Test
	fun shouldKeepSelectionDraggedByWireNextToPin() {
		for (dx in listOf(5.0, 12.0)) {
			editor.view.selectionManager.selectAll()
			val selected = editor.view.selectionManager.selectionCount
			val edges = builder.graphView.getEdgeViews().size

			drag(pin.addX(dx), pin.add(dx + 42, 42.0))

			assertEquals(selected, editor.view.selectionManager.selectionCount, "at $dx")
			assertEquals(edges, builder.graphView.getEdgeViews().size, "at $dx")
		}
	}

	/** A drag on a pin or its unselected wire next to it branches, although the press selects the wire first. */
	@Test
	fun shouldBranchWhenDraggingUnselectedWireNextToPin() {
		val previousConnectMethod = CurrentConnectMethod.defaultMethod
		CurrentConnectMethod.defaultMethod = ConnectMethod.AutoLayout
		try {
			val a = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("a", 0, 300))
			val gates = listOf(150, 450, 600).map { y -> builder.addVerticeView(TestVerticeView("g$y", loc = Point2D(301, y))) }
			val start = builder.connect(a, gates[0]).polyline.getFirstPoint()

			// On the pin, then on the wire past it
			for ((dx, gate) in listOf(3.0, 11.0).zip(gates.drop(1))) {
				editor.view.selectionManager.deselectAll()
				drag(start.addX(dx), gate.getPortConnectionPoint(gate.model.getInput<Boolean>()))
				assertSame(a.model.getOutput<Boolean>().net, gate.model.getInput<Boolean>().net, "at $dx")
			}
		} finally {
			CurrentConnectMethod.defaultMethod = previousConnectMethod
		}
	}

	@Test
	fun shouldSelectWireClickedNextToPin() {
		val x = pin.x.toInt() + 5
		val y = pin.y.toInt()
		driver.mouseMoveTo(x, y)
		driver.pressMouseAt(x, y)
		driver.releaseMouseAt(x, y)

		assertEquals(1, editor.view.selectionManager.selectionCount)
	}
}
