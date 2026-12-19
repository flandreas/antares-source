package io.antarescircuit.jabbah.graph.view.connect

import io.antarescircuit.jabbah.base.event.MouseEventType
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.graph.view.AbstractInputEventHandlerTest
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
	fun shouldBranchEveryWireDraggedFromTheSamePin() {
		// A circuit input fanned out to five gates stacked to its right, as for an ALU's operand
		val a = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("a", 0, 300))
		val gates = listOf(150, 300, 450, 600, 750).mapIndexed { i, y -> builder.addVerticeView(TestVerticeView("g$i", loc = Point2D(301, y))) }

		wire(a.output(), gates.first().input())
		// Pressed on the wire right at the pin, where the junction of the first branches sits
		gates.drop(1).forEach { wire(a.output().addX(13.0), it.input()) }

		val net = a.model.getOutput<Any>().net
		assertNotNull(net)
		gates.forEach { assertSame(net, it.model.getInput<Any>().net, it.model.name) }
		assertNoNetConflicts()
	}

	/**
	 * Right of a pin with junctions next to it, a press on the pin, on whichever wire is next to it, or on its short
	 * wire up to and on the first junction, branches.
	 */
	@Test
	fun shouldBranchFromPinWithJunctionsNextToIt() {
		val a = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("a", 0, 300))
		val gates = listOf(300, 150, 450, 600, 750, 900, 1050, 1200).map { y -> builder.addVerticeView(TestVerticeView("g$y", loc = Point2D(301, y))) }
		wire(a.output(), gates[0].input())
		wire(a.output().addX(13.0), gates[1].input())
		wire(a.output().addX(13.0), gates[2].input())

		val junction = builder.graphView.getNodeViews().minBy { it.location.x }.location
		assertEquals(a.output().y, junction.y)
		// Past the stub of two grid steps, up to and on the junction
		listOf(0.0, 3.0, 15.0, junction.x - a.output().x - 5, junction.x - a.output().x).forEachIndexed { i, dx ->
			wire(a.output().addX(dx), gates[3 + i].input())
		}

		val net = a.model.getOutput<Any>().net
		assertNotNull(net)
		gates.forEach { assertSame(net, it.model.getInput<Any>().net, it.model.name) }
		assertNoNetConflicts()
		val junctions = builder.graphView.getNodeViews().map { it.location }
		assertEquals(junctions.size, junctions.toSet().size, "$junctions")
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
		// Two grid steps away, so that the new wire keeps clear of the crossing one
		assertEquals(2.0 * Look.GRID, abs(junction.x - crossing.x) + abs(junction.y - crossing.y))
		// No wire of another net runs through the junction
		for (ev in builder.graphView.getEdgeViews()) {
			if (ev.model !== net) assertEquals(null, ev.polyline.findSegment(junction.x, junction.y, 1), "$ev")
		}
	}

	@Test
	fun shouldGiveBranchesFromAlignedPinsColumnsOfTheirOwn() {
		// Two inputs one above the other, each wired to a gate, then both branched to two gates further down
		val a = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("a", 0, 300))
		val b = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("b", 0, 342))
		val g1 = builder.addVerticeView(TestVerticeView("g1", loc = Point2D(301, 300)))
		val g2 = builder.addVerticeView(TestVerticeView("g2", loc = Point2D(301, 342)))
		val g3 = builder.addVerticeView(TestVerticeView("g3", loc = Point2D(301, 503)))
		val g4 = builder.addVerticeView(TestVerticeView("g4", loc = Point2D(301, 545)))
		wire(a.output(), g1.input())
		wire(b.output(), g2.input())

		wire(a.output(), g3.input())
		wire(b.output(), g4.input())

		assertSame(a.model.getOutput<Any>().net, g3.model.getInput<Any>().net)
		assertSame(b.model.getOutput<Any>().net, g4.model.getInput<Any>().net)
		assertNoNetConflicts()
	}

	@Test
	fun shouldRouteWiresToNeighbouringPinsInColumnsOfTheirOwn() {
		// Two pins one above the other, both wired from sources further right and below: the wires turn up next to
		// the pins, the second one in a column of its own instead of along the first one's
		val t1 = builder.addVerticeView(TestVerticeView("t1", loc = Point2D(301, 301)))
		val t2 = builder.addVerticeView(TestVerticeView("t2", loc = Point2D(301, 329)))
		val s1 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("s1", 490, 504))
		val s2 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("s2", 490, 546))
		wire(s1.output(), t2.input())
		wire(s2.output(), t1.input())

		assertSame(s1.model.getOutput<Any>().net, t2.model.getInput<Any>().net)
		assertSame(s2.model.getOutput<Any>().net, t1.model.getInput<Any>().net)
		assertNoNetConflicts()
	}

	@Test
	fun shouldWireFromPinReachedInOneMove() {
		val v3 = builder.addVerticeView(TestVerticeView("v3", loc = Point2D(300, 300)))
		// Hover v1's input, then reach its output in a single move, as a fast pointer does
		mouseMoveTo(v1.input().xInt, v1.input().yInt)
		wire(v1.output(), v3.input())

		assertNotNull(v1.model.getOutput<Any>().net)
		assertSame(v1.model.getOutput<Any>().net, v3.model.getInput<Any>().net)
		assertEquals(Point2D(100, 100), v1.location)
	}

	@Test
	fun shouldConnectWireReleasedOnBodyToNearestFreePin() {
		val v3 = builder.addVerticeView(TestVerticeView("v3", loc = Point2D(300, 300), width = 40, height = 40))
		val onBody = v3.input().add(Point2D(18, -8))
		assertTrue(v3.contains(onBody))

		wire(v1.output(), onBody)

		assertNotNull(v1.model.getOutput<Any>().net)
		assertSame(v1.model.getOutput<Any>().net, v3.model.getInput<Any>().net)
	}

	@Test
	fun shouldNotLeaveOpenWireEndInsideComponent() {
		val v3 = builder.addVerticeView(TestVerticeView("v3", loc = Point2D(300, 300), width = 40, height = 40))
		builder.connect(v2, v3)
		val onBody = v3.input().add(Point2D(18, -8))

		wire(v1.output(), onBody)

		assertEquals(null, v1.model.getOutput<Any>().net)
		assertEquals(1, builder.graphView.getEdgeViews().size)
	}

	/** Asserts that no wire runs along a wire of another net, or over its junctions. */
	private fun assertNoNetConflicts() {
		val edgeViews = builder.graphView.getEdgeViews()
		for (e in edgeViews) for (f in edgeViews) {
			if (e.model === f.model) continue
			val pe = e.polyline.getPointList()
			val pf = f.polyline.getPointList()
			for (i in 0 until pe.size - 1) for (j in 0 until pf.size - 1) {
				val (a, b) = pe[i] to pe[i + 1]
				val (c, d) = pf[j] to pf[j + 1]
				val overlap = if (a.x == b.x && c.x == d.x && a.x == c.x) {
					minOf(maxOf(a.y, b.y), maxOf(c.y, d.y)) - maxOf(minOf(a.y, b.y), minOf(c.y, d.y))
				} else if (a.y == b.y && c.y == d.y && a.y == c.y) {
					minOf(maxOf(a.x, b.x), maxOf(c.x, d.x)) - maxOf(minOf(a.x, b.x), minOf(c.x, d.x))
				} else 0.0
				assertTrue(overlap <= 0.0, "$pe overlaps $pf")
			}
		}
		for (node in builder.graphView.getNodeViews()) {
			for (e in edgeViews) {
				if (e.model !== node.model) assertEquals(null, e.polyline.findSegment(node.location.x, node.location.y, 1), "$e runs over junction ${node.location}")
			}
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
