package io.antarescircuit.jabbah.graph.view.connect

import io.antarescircuit.jabbah.base.event.MouseEventType
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.view.AbstractInputEventHandlerTest
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What a wire drawn interactively connects to: a branch from a connected pin, and junctions off crossings. */
class WiringTargetsTest : AbstractInputEventHandlerTest() {

	private lateinit var previousConnectMethod: ConnectMethod

	@BeforeTest
	fun setUp() {
		previousConnectMethod = CurrentConnectMethod.defaultMethod
		CurrentConnectMethod.defaultMethod = ConnectMethod.AutoLayout
		// Presses and drags go through the graph's handler like moves do, which picks the connector
		handler = builder.graphView.getInputEventHandler(context(MouseEventType.MOVED, 0, 0, 0))
	}

	@AfterTest
	fun tearDown() {
		CurrentConnectMethod.defaultMethod = previousConnectMethod
	}

	private fun wire(from: Point2D, to: Point2D) {
		mouseMoveTo(from.xInt, from.yInt)
		pressMouseAt(from.xInt, from.yInt)
		dragMouseTo((from.xInt + to.xInt) / 2, (from.yInt + to.yInt) / 2)
		dragMouseTo(to.xInt, to.yInt)
		releaseMouseAt(to.xInt, to.yInt)
	}

	private fun VerticeView<*>.output() = getPortConnectionPoint(model.getOutput<Any>())
	private fun VerticeView<*>.input() = getPortConnectionPoint(model.getInput<Any>())

	@Test
	fun shouldBranchWhenDraggingFromConnectedPin() {
		builder.connect(v1, v2)
		val v3 = builder.addVerticeView(TestVerticeView.createNorthInputVerticeView("v3", 300, 300))

		wire(v1.output(), v3.input())

		val net = v1.model.getOutput<Any>().net
		assertNotNull(net)
		assertSame(net, v2.model.getInput<Any>().net)
		assertSame(net, v3.model.getInput<Any>().net)
	}

	@Test
	fun shouldPlaceJunctionOffCrossingOfOtherWire() {
		// A vertical segment of v1 -> v4 crosses the horizontal wire v3 -> v5
		val v3 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v3", 100, 300))
		val v4 = builder.addVerticeView(TestVerticeView("v4", loc = Point2D(400, 500)))
		val v5 = builder.addVerticeView(TestVerticeView("v5", loc = Point2D(500, 300)))
		val a = builder.connect(v1, v4)
		val b = builder.connect(v3, v5)
		val crossing = crossingOf(a, b)
		val v6 = builder.addVerticeView(TestVerticeView.createNorthInputVerticeView("v6", crossing.xInt - 30, crossing.yInt + 100))

		wire(v6.input(), crossing)

		val net = v6.model.getInput<Any>().net
		assertNotNull(net)
		assertTrue(net === v1.model.getOutput<Any>().net || net === v3.model.getOutput<Any>().net)
		val junction = builder.graphView.getNodeViews().single().location
		assertNotEquals(crossing, junction)
		// No wire of another net runs through the junction
		for (ev in builder.graphView.getEdgeViews()) {
			if (ev.model !== net) assertEquals(null, ev.polyline.findSegment(junction.x, junction.y, 1), "$ev")
		}
	}

	/** Returns where a vertical segment of [a] crosses a horizontal one of [b]. */
	private fun crossingOf(a: EdgeView<*>, b: EdgeView<*>): Point2D {
		val pa = a.polyline.getPointList()
		val pb = b.polyline.getPointList()
		for (i in 0 until pa.size - 1) {
			if (pa[i].x != pa[i + 1].x) continue
			for (j in 0 until pb.size - 1) {
				if (pb[j].y != pb[j + 1].y) continue
				val x = pa[i].x
				val y = pb[j].y
				if (x in minOf(pb[j].x, pb[j + 1].x)..maxOf(pb[j].x, pb[j + 1].x) && y in minOf(pa[i].y, pa[i + 1].y)..maxOf(pa[i].y, pa[i + 1].y)) {
					return Point2D(x, y)
				}
			}
		}
		error("No crossing of $pa and $pb")
	}
}
