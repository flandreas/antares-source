package io.antarescircuit.jabbah.graph.view.connect

import io.antarescircuit.jabbah.base.event.MouseEvent
import io.antarescircuit.jabbah.base.event.MouseEventType
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.EditInputEventContext
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.EdgeViewSnapLocatorResult
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.net.node.NodeView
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
	 * Returns the connected pin of [edgeView]'s net that a press at [location] on [edgeView] means, if a new wire can
	 * branch off next to it: within [PIN_STUB] of its connection point, where junctions of earlier branches often sit,
	 * on whichever wire is there; or, if the pin's own wire is a piece too short to split or worth moving up to a
	 * junction, up to and around that junction.
	 */
	fun branchingPinNear(graphView: GraphView, edgeView: EdgeView<*>, location: Point2D): PortView<*>? {
		for (port in edgeView.model.ports) {
			val owner = port.owner ?: continue
			for (view in graphView.getElementViews(owner)) {
				if (view !is VerticeView<*> || !view.visible) continue
				val pin = view.getPortView(port) ?: continue
				val wire = graphView.getEdgeView(port) ?: continue
				val distance = view.getPortConnectionPoint(port).distance(location)
				val reach = max(PIN_STUB.toDouble(), stubToJunctionLength(wire, pin)?.let { it + Look.GRID / 2 } ?: 0.0)
				if (distance <= reach && branchNearPort(wire, pin) != null) return pin
			}
		}
		return null
	}

	/**
	 * Returns the pin that a drag from a press of [context] on [edgeView] in [graphView] starts a new wire from, see
	 * [branchingPinNear]. Elsewhere, the drag moves as usual: with Alt, on a junction, and on a wire that was selected.
	 */
	fun branchingPinAt(graphView: GraphView, edgeView: EdgeView<*>, context: EditInputEventContext): PortView<*>? {
		if (context.mouseEvent?.isAltDown == true || wasSelected(edgeView, context)) return null
		val pin = branchingPinNear(graphView, edgeView, context.location) ?: return null
		return pin.takeIf { graphView.getNodeViews().none { it.contains(context.location) } }
	}

	/** The last press asked about in [wasSelected], its wire, and whether that was selected before the press. */
	private var press: MouseEvent? = null
	private var pressedEdgeView: EdgeView<*>? = null
	private var pressedSelected = false

	/**
	 * Whether [edgeView] is selected, or for a press of [context], whether it was before the press: the selection tool
	 * hands a press on once more after selecting what it is on.
	 */
	private fun wasSelected(edgeView: EdgeView<*>, context: EditInputEventContext): Boolean {
		val selected = context.editor.view.selectionManager.isSelected(edgeView)
		val event = context.mouseEvent
		if (event?.type != MouseEventType.PRESSED) return selected
		if (event !== press || edgeView !== pressedEdgeView) {
			press = event
			pressedEdgeView = edgeView
			pressedSelected = selected
		}
		return pressedSelected
	}

	/** The length of [edgeView] if it runs straight from [pin] to a junction at most [BRANCH_DISTANCE] away. */
	private fun stubToJunctionLength(edgeView: EdgeView<*>, pin: PortView<*>): Double? {
		val atOrigin = edgeView.origin?.portView === pin
		if (!atOrigin && edgeView.destination?.portView !== pin) return null
		if ((if (atOrigin) edgeView.destination else edgeView.origin)?.connectableView !is NodeView<*>) return null
		val points = edgeView.polyline.getPointList()
		return points[0].distance(points[points.size - 1]).takeIf { points.size == 2 && it <= BRANCH_DISTANCE }
	}

	/**
	 * Returns the free pin nearest to [location] that [accept]s, of the topmost component whose body [location] is
	 * inside: a wire released on a component connects to the pin it was most likely meant for.
	 */
	fun pinNearInBody(graphView: GraphView, location: Point2D, accept: (PortView<*>) -> Boolean): PortView<*>? {
		for (drawable in graphView.drawables) {
			if (drawable is VerticeView<*> && drawable.visible && isInBody(drawable, location)) {
				var result: PortView<*>? = null
				var resultDistance = Double.MAX_VALUE
				for (pv in drawable.getPortViews()) {
					if (!pv.visible || pv.port.isConnected || !pv.connectable) continue
					val distance = drawable.getPortConnectionPoint(pv.port).distance(location)
					if (distance <= resultDistance && accept(pv)) {
						result = pv
						resultDistance = distance
					}
				}
				return result
			}
		}
		return null
	}

	/** Whether [location] is neither on a wire other than [edgeView] nor inside a component's body. */
	fun isFreeSpot(graphView: GraphView, location: Point2D, edgeView: EdgeView<*>): Boolean =
		graphView.drawables.none {
			it !== edgeView && it.visible && (it is VerticeView<*> && isInBody(it, location) || it is EdgeView<*> && it.contains(location))
		}

	/** Whether [location] is inside the body of [vertice]: its bounds without the pins sticking out. */
	private fun isInBody(vertice: VerticeView<*>, location: Point2D): Boolean {
		val box = vertice.boundingBox
		var minX = box.minX; var minY = box.minY; var maxX = box.maxX; var maxY = box.maxY
		if (location.x <= minX || location.x >= maxX || location.y <= minY || location.y >= maxY) return false
		for (pv in vertice.getPortViews()) {
			if (!pv.visible) continue
			val p = vertice.getPortConnectionPoint(pv.port)
			val direction = pv.relativeDirection
			when {
				direction.dx > 0 -> maxX = min(maxX, p.x - pv.length)
				direction.dx < 0 -> minX = max(minX, p.x + pv.length)
				direction.dy > 0 -> maxY = min(maxY, p.y - pv.length)
				direction.dy < 0 -> minY = max(minY, p.y + pv.length)
			}
		}
		return location.x > minX && location.x < maxX && location.y > minY && location.y < maxY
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
	 *
	 * If [clearOfOtherNets], moves further along the first segment while the branch would leave on another wire or
	 * next to another net's wire running across, so that branches from neighbouring pins get columns of their own.
	 * [ignoredEdgeView] is the wire being drawn, if any, which is no obstacle.
	 */
	fun branchPointNearPort(
		edgeView: EdgeView<*>,
		portView: PortView<*>,
		outgoing: Boolean,
		clearOfOtherNets: Boolean = false,
		ignoredEdgeView: EdgeView<*>? = null
	): EdgeViewSnapLocatorResult? {
		val atOrigin = edgeView.origin?.portView === portView
		if (!atOrigin && edgeView.destination?.portView !== portView) return null
		return branchPointNearEnd(edgeView, atOrigin, outgoing, clearOfOtherNets, ignoredEdgeView)
	}

	/**
	 * Returns the wire to branch off for a new wire from the connected pin [portView], and where: next to the pin on
	 * its wire [edgeView] (see [branchPointNearPort]), or, if that wire ends in a junction too close to the pin to branch
	 * before it (after earlier branches from the pin), on the wires going on from there, straight on first.
	 */
	fun branchNearPort(
		edgeView: EdgeView<*>,
		portView: PortView<*>,
		clearOfOtherNets: Boolean = false,
		ignoredEdgeView: EdgeView<*>? = null
	): Pair<EdgeView<*>, EdgeViewSnapLocatorResult>? {
		val atOrigin = edgeView.origin?.portView === portView
		if (!atOrigin && edgeView.destination?.portView !== portView) return null
		return branchNearEnd(edgeView, atOrigin, clearOfOtherNets, ignoredEdgeView, MAX_BRANCH_JUNCTIONS)
	}

	/** See [branchNearPort]: branches off [edgeView] next to its origin ([atOrigin]) or destination end. */
	private fun branchNearEnd(
		edgeView: EdgeView<*>,
		atOrigin: Boolean,
		clearOfOtherNets: Boolean,
		ignoredEdgeView: EdgeView<*>?,
		junctions: Int
	): Pair<EdgeView<*>, EdgeViewSnapLocatorResult>? {
		val node = (if (atOrigin) edgeView.destination else edgeView.origin)?.connectableView as? NodeView<*>
		// Not on the junction at the other end, which would add a junction on top of it
		branchPointNearEnd(edgeView, atOrigin, outgoing = false, clearOfOtherNets, ignoredEdgeView)
			?.takeIf { node == null || it.location.distance(node.location) >= Look.GRID }
			?.let { return edgeView to it }
		if (junctions == 0 || node == null) return null
		// The direction going straight on through the junction
		val straight = directionAt(edgeView, node).let { Point2D(0.0 - it.x, 0.0 - it.y) }
		return node.getEdgeViews().filter { it !== edgeView && it !== ignoredEdgeView }
			.sortedByDescending { directionAt(it, node) == straight }
			.firstNotNullOfOrNull { branchNearEnd(it, it.origin?.connectableView === node, clearOfOtherNets, ignoredEdgeView, junctions - 1) }
	}

	/** The direction in which [edgeView] leaves [node], one of its ends. */
	private fun directionAt(edgeView: EdgeView<*>, node: NodeView<*>): Point2D {
		val points = edgeView.polyline.getPointList()
		val (a, b) = if (edgeView.origin?.connectableView === node) points[0] to points[1] else points[points.size - 1] to points[points.size - 2]
		return Point2D(sign(b.x - a.x), sign(b.y - a.y))
	}

	/** Like [branchPointNearPort], for the origin ([atOrigin]) or the destination end of [edgeView]. */
	private fun branchPointNearEnd(
		edgeView: EdgeView<*>,
		atOrigin: Boolean,
		outgoing: Boolean,
		clearOfOtherNets: Boolean,
		ignoredEdgeView: EdgeView<*>?
	): EdgeViewSnapLocatorResult? {
		val points = edgeView.polyline.getPointList()
		if (points.size < 2) return null
		val end = if (atOrigin) points[0] else points[points.size - 1]
		val next = if (atOrigin) points[1] else points[points.size - 2]
		val length = abs(next.x - end.x) + abs(next.y - end.y)
		val dx = sign(next.x - end.x)
		val dy = sign(next.y - end.y)
		var distance = min(length, BRANCH_DISTANCE.toDouble())
		val graphView = edgeView.parent as? GraphView
		if (clearOfOtherNets && graphView != null) {
			// The first free column, else the one whose nearest conflict is farthest away
			var best = distance
			var bestConflict = -1.0
			var d = distance
			while (true) {
				val conflict = nearestCrossingConflict(graphView, edgeView, ignoredEdgeView, Point2D(end.x + dx * d, end.y + dy * d), horizontal = dy == 0.0)
				if (conflict > bestConflict) {
					best = d
					bestConflict = conflict
				}
				if (conflict > BRANCH_REACH || d >= length) break
				d = min(d + Look.GRID, length)
			}
			distance = best
		}
		return edgeView.snap(end.x + dx * distance, end.y + dy * distance, outgoing, null)
	}

	/**
	 * How far from [p], on [edgeView]'s segment that is [horizontal] or else vertical, the nearest wire of another net
	 * runs across closer than [BRANCH_CLEARANCE] to the column (or row) through [p], measured along it: `0.0` if one
	 * crosses there, [Double.MAX_VALUE] if none.
	 */
	private fun nearestCrossingConflict(graphView: GraphView, edgeView: EdgeView<*>, ignoredEdgeView: EdgeView<*>?, p: Point2D, horizontal: Boolean): Double {
		var result = Double.MAX_VALUE
		for (other in graphView.getEdgeViews()) {
			if (other.model === edgeView.model || other === ignoredEdgeView) continue
			val points = other.polyline.getPointList()
			for (i in 0 until points.size - 1) {
				val a = points[i]
				val b = points[i + 1]
				// Segments running across the wire, i.e. along the column through p
				val across = if (horizontal) a.x == b.x else a.y == b.y
				if (!across) continue
				val offset = if (horizontal) abs(a.x - p.x) else abs(a.y - p.y)
				if (offset >= BRANCH_CLEARANCE) continue
				val lo = if (horizontal) min(a.y, b.y) else min(a.x, b.x)
				val hi = if (horizontal) max(a.y, b.y) else max(a.x, b.x)
				val at = if (horizontal) p.y else p.x
				result = min(result, max(0.0, max(lo - at, at - hi)))
			}
		}
		return result
	}

	/**
	 * Moves [result], a snap to [edgeView], off any other wire crossing there, along the segment towards [location]
	 * (or away from it if that's not possible): two grid steps, so that the new wire keeps clear of the crossing one,
	 * else one. A junction never sits on a wire it isn't part of. Returns `null` if no side is free.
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
		for (side in listOf(2 * first, -2 * first, first, -first)) {
			val x = result.location.x + if (horizontal) side * Look.GRID else 0.0
			val y = result.location.y + if (horizontal) 0.0 else side * Look.GRID
			val moved = edgeView.snap(x, y, outgoing, null) ?: continue
			if (moved.location != result.location && !isOnOtherWire(graphView, edgeView, ignoredEdgeView, moved.location)) {
				return moved
			}
		}
		return null
	}

	/** The stub that wires keep straight at a pin. */
	private const val PIN_STUB = 2 * Look.GRID

	/** How many junctions next to a pin [branchNearPort] passes to find room for a branch. */
	private const val MAX_BRANCH_JUNCTIONS = 4

	/** One grid step more than the stub that wires keep straight at a pin. */
	private const val BRANCH_DISTANCE = 3 * Look.GRID

	/** The minimum distance between a branch and a wire of another net running parallel to it. */
	private const val BRANCH_CLEARANCE = 2 * Look.GRID

	/** How far along a branch's column wires of other nets are considered in the way. */
	private const val BRANCH_REACH = 30 * Look.GRID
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
