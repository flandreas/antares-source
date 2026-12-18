package io.antarescircuit.jabbah.graph.view.connect

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.EdgeViewSnapLocatorResult
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.port.PortView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/** Finds what a wire end at a location connects to: pins before wires, and never a wire just passing a crossing. */
internal object WireTargets {

	/**
	 * Returns the [PortView] whose connection point is at [location], of the topmost [VerticeView] that has one there.
	 * Pins take precedence over wires that happen to run over them.
	 */
	fun portViewAt(graphView: GraphView, location: Point2D): PortView<*>? {
		for (drawable in graphView.drawables) {
			if (drawable is VerticeView<*> && drawable.visible && drawable.contains(location)) {
				drawable.getPortViewAtConnectionPoint(location)?.let { return it }
			}
		}
		return null
	}

	/**
	 * Returns the wire at [location] other than those of [excludedNet]; at a crossing, the one whose segment is
	 * nearest to [location], [preferred] if it is one of the nearest.
	 */
	fun edgeViewAt(graphView: GraphView, location: Point2D, excludedNet: Any?, preferred: EdgeView<*>? = null): EdgeView<*>? {
		var result: EdgeView<*>? = null
		var resultDistance = Double.MAX_VALUE
		for (drawable in graphView.drawables) {
			if (drawable !is EdgeView<*> || (excludedNet != null && drawable.model === excludedNet) || !drawable.contains(location)) continue
			val distance = distance(drawable.polyline.getPointList(), location)
			if (distance < resultDistance || distance == resultDistance && drawable === preferred) {
				result = drawable
				resultDistance = distance
			}
		}
		return result
	}

	/**
	 * Returns the point next to its end at [portView] where a new wire branches off [edgeView]: one grid step past
	 * the pin's minimum stub length along the wire, or its first corner if that is closer. `null` if the wire is too short.
	 */
	fun branchPointNearPort(edgeView: EdgeView<*>, portView: PortView<*>, outgoing: Boolean): EdgeViewSnapLocatorResult? {
		val points = edgeView.polyline.getPointList()
		if (points.size < 2) return null
		val atOrigin = edgeView.origin?.portView === portView
		if (!atOrigin && edgeView.destination?.portView !== portView) return null
		val end = if (atOrigin) points[0] else points[points.size - 1]
		val next = if (atOrigin) points[1] else points[points.size - 2]
		val length = abs(next.x - end.x) + abs(next.y - end.y)
		val distance = min(length, (BRANCH_DISTANCE).toDouble())
		val candidate = Point2D(end.x + sign(next.x - end.x) * distance, end.y + sign(next.y - end.y) * distance)
		return edgeView.snap(candidate.x, candidate.y, outgoing, null)
	}

	/**
	 * Moves [result], a snap to [edgeView], off any other wire crossing there, one grid step along the segment towards
	 * [location] (or away from it if that's not possible), so that a junction never sits on a wire it isn't part of.
	 * Returns `null` if neither side is free.
	 */
	fun avoidCrossing(
		graphView: GraphView,
		edgeView: EdgeView<*>,
		ignoredEdgeView: EdgeView<*>?,
		result: EdgeViewSnapLocatorResult,
		location: Point2D,
		outgoing: Boolean
	): EdgeViewSnapLocatorResult? {
		if (!isOnOtherWire(graphView, edgeView, ignoredEdgeView, result.location)) return result
		val horizontal = edgeView.polyline.isSegmentHorizontal(result.segmentIndex)
		val towards = if (horizontal) location.x - result.location.x else location.y - result.location.y
		val first = if (towards < 0) -1.0 else 1.0
		for (side in listOf(first, -first)) {
			val x = result.location.x + if (horizontal) side * Look.GRID else 0.0
			val y = result.location.y + if (horizontal) 0.0 else side * Look.GRID
			val moved = edgeView.snap(x, y, outgoing, null) ?: continue
			if (moved.location != result.location && !isOnOtherWire(graphView, edgeView, ignoredEdgeView, moved.location)) {
				return moved
			}
		}
		return null
	}

	/**
	 * Returns the pin at an end of [edgeView] that [location] is on or next to: on the wire's stub at the pin, which
	 * is too close to split or worth moving, so a drag there starts a new wire from that pin.
	 */
	fun pinNear(edgeView: EdgeView<*>, location: Point2D): PortView<*>? =
		listOfNotNull(edgeView.origin?.portView, edgeView.destination?.portView).firstOrNull { isNearPin(it, location) }

	/** Whether [location] is on [pin]'s connection point or within the stub of a wire there. */
	fun isNearPin(pin: PortView<*>, location: Point2D): Boolean {
		val owner = pin.owner ?: return false
		return owner.getPortViewAtConnectionPoint(location) === pin
			|| owner.getPortConnectionPoint(pin.port).distance(location) <= PIN_STUB
	}

	/** The stub that wires keep straight at a pin. */
	private const val PIN_STUB = 2 * Look.GRID

	/** One grid step more than the stub that wires keep straight at a pin. */
	private const val BRANCH_DISTANCE = 3 * Look.GRID

	private fun isOnOtherWire(graphView: GraphView, edgeView: EdgeView<*>, ignoredEdgeView: EdgeView<*>?, p: Point2D): Boolean {
		for (drawable in graphView.drawables) {
			if (drawable is EdgeView<*> && drawable !== edgeView && drawable !== ignoredEdgeView && drawable.polyline.findSegment(p.x, p.y, 1) != null) {
				return true
			}
		}
		return false
	}

	/** The distance of [p] from the nearest segment of the orthogonal polyline [points]. */
	private fun distance(points: List<Point2D>, p: Point2D): Double {
		var result = Double.MAX_VALUE
		for (i in 0 until points.size - 1) {
			val a = points[i]
			val b = points[i + 1]
			val dx = max(0.0, max(min(a.x, b.x) - p.x, p.x - max(a.x, b.x)))
			val dy = max(0.0, max(min(a.y, b.y) - p.y, p.y - max(a.y, b.y)))
			result = min(result, dx + dy)
		}
		return result
	}
}
