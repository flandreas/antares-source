package io.antarescircuit.jabbah.graph.view.net.edge

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.RectangularShape
import io.antarescircuit.jabbah.draw.polyline.Polyline
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.VerticeView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A snapshot of the wires and components of a [GraphView], so that [OrthoEdgeViewLayouter] can score candidate routes
 * of a wire cheaply: a candidate should not run over a pin end (it would look connected, and later drops there would
 * land on the wire), not cross component bodies, and not overlap or crowd other wires.
 *
 * Everything is checked against bounding boxes first, so a candidate only looks at the few wires and components
 * it comes near, however large the circuit is. One snapshot can serve several layouts while components don't move
 * (see [EdgeLayoutBatch]), with [wireChanged] after each.
 */
internal class LayoutObstacles(graphView: GraphView) {

	companion object {
		/** Tolerance for a point lying on a segment. */
		private const val EPS = 1.0

		/** The preferred minimum distance between parallel wires: just under two grid steps. */
		const val CLEARANCE = 2.0 * Look.GRID - 1

		/**
		 * How far beyond the begin and end points, and beyond the components a route goes around, candidate routes
		 * and their conflicts can reach: pin stubs, displacements and clearances.
		 */
		private const val REACH = 6.0 * Look.GRID
	}

	private val edgeViews = graphView.getEdgeViews()

	/** The points of each of [edgeViews]. */
	private val wires = ArrayList<List<Point2D>>(edgeViews.size)

	/** The net of each of [edgeViews]. */
	private val nets = ArrayList<Any?>(edgeViews.size)

	/** minX, minY, maxX, maxY of each of [wires]. */
	private val wireBoxes = DoubleArray(4 * edgeViews.size)

	/** The index in [edgeViews] of the wire being laid out, which is no obstacle to itself. */
	private var laidOut = -1

	/** The net of the wire being laid out, whose other wires it may touch; `null` if unknown. */
	private var laidOutNet: Any? = null

	/** The begin point of the wire being laid out, whose pin is not an obstacle. */
	private var begin = Point2D.ZERO

	/** The end point of the wire being laid out, whose pin is not an obstacle. */
	private var end = Point2D.ZERO

	private val vertices = ArrayList<VerticeView<*>>()

	/** minX, minY, maxX, maxY of each of [vertices], including its pins and labels. */
	private val vertexBoxes: DoubleArray

	/**
	 * The body box (minX, minY, maxX, maxY: the vertex box without pins) followed by the pin ends (x, y, x, y, ...) of
	 * each of [vertices], collected when first needed.
	 */
	private val details: Array<DoubleArray?>

	init {
		for (i in edgeViews.indices) {
			wires.add(edgeViews[i].polyline.getPointList())
			nets.add(edgeViews[i].model)
			putBox(wireBoxes, i, edgeViews[i].polyline.boundingBox)
		}
		val verticeViews = graphView.getVerticeViews()
		vertexBoxes = DoubleArray(4 * verticeViews.size)
		for (vertice in verticeViews) {
			if (!vertice.visible) continue
			putBox(vertexBoxes, vertices.size, vertice.boundingBox)
			vertices.add(vertice)
		}
		details = arrayOfNulls(vertices.size)
	}

	/** The indices of the wires near the current layout, see [use]. */
	private var nearWires = IntArray(0)
	private var nearWireCount = 0

	/** The indices of the components near the current layout, see [use]. */
	private var nearVertices = IntArray(0)
	private var nearVertexCount = 0

	/**
	 * Prepares scoring routes of [edgeView] (if any) between [begin] and [end]. Only looks at the obstacles in the
	 * area that candidate routes can reach: around [begin] and [end], extended by the components there, which
	 * routes may go around.
	 */
	fun use(edgeView: EdgeView<*>?, begin: Point2D, end: Point2D): LayoutObstacles {
		laidOut = if (edgeView == null) -1 else edgeViews.indexOfFirst { it === edgeView }
		laidOutNet = edgeView?.model
		this.begin = begin
		this.end = end

		val area = doubleArrayOf(min(begin.x, end.x), min(begin.y, end.y), max(begin.x, end.x), max(begin.y, end.y))
		val inner = area.copyOf()
		for (v in 0 until vertices.size) {
			if (intersects(inner, vertexBoxes, v, REACH)) {
				area[0] = min(area[0], vertexBoxes[4 * v]); area[1] = min(area[1], vertexBoxes[4 * v + 1])
				area[2] = max(area[2], vertexBoxes[4 * v + 2]); area[3] = max(area[3], vertexBoxes[4 * v + 3])
			}
		}
		if (nearVertices.size < vertices.size) nearVertices = IntArray(vertices.size)
		nearVertexCount = 0
		for (v in 0 until vertices.size) {
			if (intersects(area, vertexBoxes, v, REACH)) nearVertices[nearVertexCount++] = v
		}
		if (nearWires.size < wires.size) nearWires = IntArray(wires.size)
		nearWireCount = 0
		for (w in 0 until wires.size) {
			if (w != laidOut && intersects(area, wireBoxes, w, REACH)) nearWires[nearWireCount++] = w
		}
		return this
	}

	/** Updates the snapshot after [edgeView] got new points. */
	fun wireChanged(edgeView: EdgeView<*>) {
		val i = edgeViews.indexOfFirst { it === edgeView }
		if (i >= 0) {
			wires[i] = edgeView.polyline.getPointList()
			nets[i] = edgeView.model
			putBox(wireBoxes, i, edgeView.polyline.boundingBox)
		}
	}

	private fun putBox(boxes: DoubleArray, index: Int, box: RectangularShape) {
		boxes[4 * index] = box.minX
		boxes[4 * index + 1] = box.minY
		boxes[4 * index + 2] = box.maxX
		boxes[4 * index + 3] = box.maxY
	}

	/** The scores of a candidate route, see [score]. */
	class Score(val pinHits: Int, val netConflicts: Int, val bodyCrossings: Int, val overlaps: Int, val intersections: Int, val crowding: Int, val length: Double) {
		companion object {
			val ZERO = Score(0, 0, 0, 0, 0, 0, 0.0)
		}
	}

	/**
	 * Scores the route [points]. [Net conflicts][Score.netConflicts], wire [overlaps][Score.overlaps],
	 * [intersections][Score.intersections] and [crowding][Score.crowding] (parallel segments closer than [CLEARANCE])
	 * are only counted if [withWires].
	 */
	fun score(points: List<Point2D>, withWires: Boolean): Score {
		var length = 0.0
		for (i in 0 until points.size - 1) {
			length += abs(points[i + 1].x - points[i].x) + abs(points[i + 1].y - points[i].y)
		}
		return Score(
			pinHits = countPinHits(points, 0, points.size - 1),
			netConflicts = if (withWires) countNetConflicts(points, 0, points.size - 1) else 0,
			bodyCrossings = countBodyCrossings(points, 0, points.size - 1),
			overlaps = if (withWires) countWireConflicts(points, 0, points.size - 1, Polyline.OVERLAPS_SIZE.toDouble(), 0.0) else 0,
			intersections = if (withWires) countWireConflicts(points, 0, points.size - 1, null, 0.0) else 0,
			crowding = if (withWires) countWireConflicts(points, 0, points.size - 1, CLEARANCE, CLEARANCE) else 0,
			length = length
		)
	}

	/**
	 * Determines whether the segments [from] until [to] of [points] stay clear of pin ends and component bodies,
	 * and, if [wireClearance] is not `null`, keep at least that distance from parallel segments of other wires.
	 */
	fun isClear(points: List<Point2D>, from: Int, to: Int, wireClearance: Double?): Boolean =
		countPinHits(points, from, to) == 0
			&& countBodyCrossings(points, from, to) == 0
			&& (wireClearance == null || countWireConflicts(points, from, to, wireClearance, 0.0) == 0)

	/**
	 * Counts the places where the segments [from] until [to] of [points] would look connected to a wire of another
	 * net: running along it, or a corner or end of one lying on the other (a T, a corner touch, or passing a junction
	 * dot). Plain crossings don't count, nor the begin and end points of the route being laid out.
	 */
	fun countNetConflicts(points: List<Point2D>, from: Int, to: Int): Int {
		var count = 0
		val route = routeBox(points, from, to)
		for (i in 0 until nearWireCount) {
			val w = nearWires[i]
			if (laidOutNet != null && nets[w] === laidOutNet) continue
			if (!intersects(route, wireBoxes, w, EPS)) continue
			val other = wires[w]
			for (s in from until to) {
				val a = points[s]
				val b = points[s + 1]
				if (min(a.x, b.x) > wireBoxes[4 * w + 2] + EPS || max(a.x, b.x) < wireBoxes[4 * w] - EPS
					|| min(a.y, b.y) > wireBoxes[4 * w + 3] + EPS || max(a.y, b.y) < wireBoxes[4 * w + 1] - EPS) continue
				for (o in 0 until other.size - 1) {
					if (touches(a, b, other[o], other[o + 1])) count++
				}
			}
		}
		return count
	}

	/**
	 * Whether the orthogonal segments [a]-[b] and [c]-[d] look connected: they run along each other (or meet end to
	 * end), or meet where one of them ends or turns, other than at [begin] or [end].
	 */
	private fun touches(a: Point2D, b: Point2D, c: Point2D, d: Point2D): Boolean {
		if (areParallelAndClose(a, b, c, d, Polyline.OVERLAPS_SIZE.toDouble(), EPS)) return true
		val x: Double
		val y: Double
		if (a.y == b.y && c.x == d.x) {
			x = c.x; y = a.y
		} else if (a.x == b.x && c.y == d.y) {
			x = a.x; y = c.y
		} else {
			return false
		}
		if (!isOnSegment(x, y, a, b) || !isOnSegment(x, y, c, d) || isNear(x, y, begin) || isNear(x, y, end)) return false
		return isNear(x, y, a) || isNear(x, y, b) || isNear(x, y, c) || isNear(x, y, d)
	}

	/**
	 * Returns the extent (min, max) along the y axis if [alongY], else along the x axis, of the components that
	 * intersect the inside of the rectangle spanned by [x1], [y1], [x2], [y2], or `null` if there are none.
	 */
	fun blockedSpan(x1: Double, y1: Double, x2: Double, y2: Double, alongY: Boolean): Pair<Double, Double>? {
		val minX = min(x1, x2); val maxX = max(x1, x2); val minY = min(y1, y2); val maxY = max(y1, y2)
		var low = Double.MAX_VALUE
		var high = -Double.MAX_VALUE
		for (i in 0 until nearVertexCount) {
			val v = nearVertices[i]
			val bx1 = vertexBoxes[4 * v]; val by1 = vertexBoxes[4 * v + 1]; val bx2 = vertexBoxes[4 * v + 2]; val by2 = vertexBoxes[4 * v + 3]
			if (bx1 + EPS < maxX && bx2 - EPS > minX && by1 + EPS < maxY && by2 - EPS > minY) {
				low = min(low, if (alongY) by1 else bx1)
				high = max(high, if (alongY) by2 else bx2)
			}
		}
		return if (low <= high) Pair(low, high) else null
	}

	/** Counts the pin ends, other than at [begin] and [end], that the segments [from] until [to] run over. */
	private fun countPinHits(points: List<Point2D>, from: Int, to: Int): Int {
		var count = 0
		val route = routeBox(points, from, to)
		for (i in 0 until nearVertexCount) {
			val v = nearVertices[i]
			if (!intersects(route, vertexBoxes, v, EPS)) continue
			val pins = detailsOf(v)
			var p = 4
			while (p < pins.size) {
				val x = pins[p]; val y = pins[p + 1]
				p += 2
				if (isNear(x, y, begin) || isNear(x, y, end)) continue
				for (s in from until to) {
					if (isOnSegment(x, y, points[s], points[s + 1])) {
						count++
						break
					}
				}
			}
		}
		return count
	}

	/** Counts the segments [from] until [to] that run through the inside of a component. */
	private fun countBodyCrossings(points: List<Point2D>, from: Int, to: Int): Int {
		var count = 0
		val route = routeBox(points, from, to)
		for (i in 0 until nearVertexCount) {
			val v = nearVertices[i]
			if (!intersects(route, vertexBoxes, v, 0.0)) continue
			val body = detailsOf(v)
			val minX = body[0] + EPS
			val minY = body[1] + EPS
			val maxX = body[2] - EPS
			val maxY = body[3] - EPS
			for (s in from until to) {
				val a = points[s]
				val b = points[s + 1]
				if (min(a.x, b.x) < maxX && max(a.x, b.x) > minX && min(a.y, b.y) < maxY && max(a.y, b.y) > minY) {
					count++
				}
			}
		}
		return count
	}

	/**
	 * Counts the pairs of a segment [from] until [to] of [points] and a segment of another wire that cross if
	 * [distance] is `null`, or else that are parallel, at most [distance] apart and overlap in their extents, or
	 * come closer than [gap] end to end.
	 */
	private fun countWireConflicts(points: List<Point2D>, from: Int, to: Int, distance: Double?, gap: Double): Int {
		var count = 0
		val route = routeBox(points, from, to)
		val margin = (distance ?: 0.0) + gap + EPS
		for (i in 0 until nearWireCount) {
			val w = nearWires[i]
			if (!intersects(route, wireBoxes, w, margin)) continue
			val other = wires[w]
			for (s in from until to) {
				val a = points[s]
				val b = points[s + 1]
				for (o in 0 until other.size - 1) {
					val conflict = if (distance == null) doCross(a, b, other[o], other[o + 1]) else areParallelAndClose(a, b, other[o], other[o + 1], distance, gap)
					if (conflict) count++
				}
			}
		}
		return count
	}

	private fun detailsOf(v: Int): DoubleArray {
		details[v]?.let { return it }
		val vertice = vertices[v]
		val portViews = vertice.getPortViews()
		val result = DoubleArray(4 + 2 * portViews.size)
		vertexBoxes.copyInto(result, 0, 4 * v, 4 * v + 4)
		var i = 4
		for (portView in portViews) {
			if (!portView.visible) continue
			val p = vertice.getPortConnectionPoint(portView.port)
			result[i++] = p.x
			result[i++] = p.y
			// Cut the pin off the body box: the pin starts at the body, the length away from its end
			val direction = portView.relativeDirection
			val baseX = p.x - direction.dx * portView.length
			val baseY = p.y - direction.dy * portView.length
			when {
				direction.dx > 0 -> result[2] = min(result[2], baseX)
				direction.dx < 0 -> result[0] = max(result[0], baseX)
				direction.dy > 0 -> result[3] = min(result[3], baseY)
				direction.dy < 0 -> result[1] = max(result[1], baseY)
			}
		}
		return (if (i < result.size) result.copyOf(i) else result).also { details[v] = it }
	}

	/** Returns the bounding box (minX, minY, maxX, maxY) of the points [from] to [to] of [points]. */
	private fun routeBox(points: List<Point2D>, from: Int, to: Int): DoubleArray {
		var minX = points[from].x; var maxX = minX; var minY = points[from].y; var maxY = minY
		for (i in from + 1..to) {
			val p = points[i]
			if (p.x < minX) minX = p.x else if (p.x > maxX) maxX = p.x
			if (p.y < minY) minY = p.y else if (p.y > maxY) maxY = p.y
		}
		return doubleArrayOf(minX, minY, maxX, maxY)
	}

	/** Checks whether [route], grown by [margin], intersects box [index] of [boxes]. */
	private fun intersects(route: DoubleArray, boxes: DoubleArray, index: Int, margin: Double): Boolean =
		boxes[4 * index] <= route[2] + margin && boxes[4 * index + 2] >= route[0] - margin
			&& boxes[4 * index + 1] <= route[3] + margin && boxes[4 * index + 3] >= route[1] - margin

	private fun isNear(x: Double, y: Double, p: Point2D): Boolean = abs(x - p.x) <= EPS && abs(y - p.y) <= EPS

	private fun isOnSegment(x: Double, y: Double, a: Point2D, b: Point2D): Boolean =
		x >= min(a.x, b.x) - EPS && x <= max(a.x, b.x) + EPS && y >= min(a.y, b.y) - EPS && y <= max(a.y, b.y) + EPS

	private fun areParallelAndClose(a: Point2D, b: Point2D, c: Point2D, d: Point2D, distance: Double, gap: Double): Boolean {
		val horizontal = a.y == b.y && a.x != b.x
		val vertical = a.x == b.x && a.y != b.y
		return if (horizontal && c.y == d.y) {
			abs(a.y - c.y) <= distance + 0.001 && max(min(a.x, b.x), min(c.x, d.x)) < min(max(a.x, b.x), max(c.x, d.x)) + gap
		} else if (vertical && c.x == d.x) {
			abs(a.x - c.x) <= distance + 0.001 && max(min(a.y, b.y), min(c.y, d.y)) < min(max(a.y, b.y), max(c.y, d.y)) + gap
		} else {
			false
		}
	}

	private fun doCross(a: Point2D, b: Point2D, c: Point2D, d: Point2D): Boolean =
		if (a.y == b.y && c.x == d.x) {
			c.x >= min(a.x, b.x) && c.x <= max(a.x, b.x) && a.y >= min(c.y, d.y) && a.y <= max(c.y, d.y)
		} else if (a.x == b.x && c.y == d.y) {
			c.y >= min(a.y, b.y) && c.y <= max(a.y, b.y) && a.x >= min(c.x, d.x) && a.x <= max(c.x, d.x)
		} else {
			false
		}
}
