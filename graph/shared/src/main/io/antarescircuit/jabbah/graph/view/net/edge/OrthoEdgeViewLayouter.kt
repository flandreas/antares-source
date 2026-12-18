package io.antarescircuit.jabbah.graph.view.net.edge

import io.antarescircuit.jabbah.base.collection.Pair
import io.antarescircuit.jabbah.edit.SnapResult
import io.antarescircuit.jabbah.edit.Snapper
import io.antarescircuit.jabbah.edit.model.polyline.CompactablePolyline
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.polyline.Polyline
import io.antarescircuit.jabbah.edit.Look
import kotlin.math.abs

/**
 * Layout algorithm for [LayoutType.ORTHOGONAL].
 */
object OrthoEdgeViewLayouter : EdgeViewLayouter {

	/** The name of the [Boolean] property that controls whether advanced layout is to be applied. */
	const val PROP_ADVANCED_LAYOUT = "graph.advancedEdgeViewLayout"

	private val LOG by logger(OrthoEdgeViewLayouter::class)

	private const val END_LENGTH = 2 * Look.GRID

	private val useAdvancedLayout: Boolean by lazy { BaseModule.properties.getBoolean(PROP_ADVANCED_LAYOUT) }

	/**
	 * The distance to be applied when displacing segments in order to avoid overlapping.
	 */
	private const val DISPLACEMENT = Look.GRID

	private const val CLEARANCE = LayoutObstacles.CLEARANCE

	/** How many grid steps the stub at a pin may be extended to keep a route off another net, see [layout]. */
	private const val MAX_STUB_EXTENSION = 3

	private fun checkDirections(boundary: LayoutBoundary, directions: Set<Direction>): Boolean {
		return boundary.isPort
			|| boundary.directions.isEmpty()
			|| boundary.directions.any { directions.contains(it) }
	}

	fun layout(edgeView: EdgeView<*>?, graphView: GraphView, begin: LayoutBoundary, end: LayoutBoundary): List<Point2D> {
		if (begin.point == end.point) {
			return listOf(begin.point, end.point)
		}

		// Holds all generated solutions
		val solutions = mutableListOf<Solution>()

		val obstacles = EdgeLayoutBatch.obstacles(graphView).use(edgeView, begin.point, end.point)

		// Create possible solutions by first creating a Point list that only contains the first and last segments,
		// and by then completing these lists in all possible ways, which yields the different solutions.
		val create = { beginStub: Double, endStub: Double ->
			if (checkDirections(begin, beginDirectionsD) && checkDirections(end, endDirectionsD)) {
				createSolutions(solutions, begin, end, beginStub, endStub) { a, b -> createD(a, b, graphView.snapper, obstacles) }
			}
			if (checkDirections(begin, beginDirectionsC) && checkDirections(end, endDirectionsC)) {
				createSolutions(solutions, begin, end, beginStub, endStub) { a, b -> createC(a, b, graphView.snapper, obstacles) }
			}
			if (checkDirections(begin, beginDirectionsB) && checkDirections(end, endDirectionsB)) {
				createSolutions(solutions, begin, end, beginStub, endStub) { a, b -> createB(a, b) }
			}
			if (checkDirections(begin, beginDirectionsA) && checkDirections(end, endDirectionsA)) {
				createSolutions(solutions, begin, end, beginStub, endStub) { a, b -> createA(a, b) }
			}
		}
		create(END_LENGTH.toDouble(), END_LENGTH.toDouble())

		if (LOG.isTraceEnabled()) {
			LOG.trace("solutions:")
			solutions.forEach { LOG.trace("- ${it.polyline}") }
		}

		if (solutions.isEmpty()) {
			// begin and end must both be collinear and counter-directive
			LOG.trace("using fallback solution")
			return createFallbackSolution(begin.point, end.point)
		}
		// Where the best route looks connected to another net next to a pin, e.g. along the stub of the pin next to its
		// own, longer stubs at that pin may give it a column (or row) of its own. Skipped while dragging many wires.
		val refine = useAdvancedLayout && !EdgeLayoutBatch.isLarge
		val extendAt = { points: List<Point2D> ->
			Pair(
				begin.isPort && points.size > 2 && obstacles.countNetConflicts(points, 0, 2) > 0,
				end.isPort && points.size > 2 && obstacles.countNetConflicts(points, points.size - 3, points.size - 1) > 0
			)
		}
		if (solutions.size == 1) {
			if (!refine) return solutions[0].polyline.points
			val (atBegin, atEnd) = extendAt(solutions[0].polyline.points)
			if (!atBegin && !atEnd) return solutions[0].polyline.points
		}

		for (solution in solutions) {
			solution.score = obstacles.score(solution.polyline.points, withWires = useAdvancedLayout)
		}
		val evaluator = SolutionEvaluator(edgeView)
		solutions.sortWith(evaluator)

		if (refine && solutions[0].score.netConflicts > 0) {
			val (atBegin, atEnd) = extendAt(solutions[0].polyline.points)
			if (atBegin || atEnd) {
				val count = solutions.size
				for (k in 1..MAX_STUB_EXTENSION) {
					val longer = END_LENGTH + k * DISPLACEMENT.toDouble()
					if (atBegin) create(longer, END_LENGTH.toDouble())
					if (atEnd) create(END_LENGTH.toDouble(), longer)
				}
				for (i in count until solutions.size) {
					solutions[i].score = obstacles.score(solutions[i].polyline.points, withWires = true)
				}
				solutions.sortWith(evaluator)
			}
		}
		val minIndex = 0

		if (LOG.isTraceEnabled()) {
			LOG.trace("Choosing solution with ${solutions[minIndex].polyline.size} points")
		}

		return solutions[minIndex].polyline.points
	}

	/** ---- [EdgeViewLayouter] */

	override fun layoutOrigin(edgeView: EdgeView<*>, graphView: GraphView, begin: LayoutBoundary, end: LayoutBoundary, destPointIndex: Int, compact: Boolean) {
		val points = mutableListOf<Point2D>()
		points.addAll(layout(edgeView, graphView, begin, end))
		points.addAll(edgeView.polyline.getPoints(destPointIndex + 1, edgeView.polyline.pointsCount))
		edgeView.setLaidOutPoints(points, compact)
	}

	override fun layoutDestination(edgeView: EdgeView<*>, graphView: GraphView, begin: LayoutBoundary, end: LayoutBoundary, origPointIndex: Int, compact: Boolean) {
		val points = mutableListOf<Point2D>()
		points.addAll(layout(edgeView, graphView, begin, end))
		points.addAll(0, edgeView.polyline.getPoints(0, origPointIndex))
		edgeView.setLaidOutPoints(points, compact)
	}

	override fun layoutAll(edgeView: EdgeView<*>, graphView: GraphView, begin: LayoutBoundary, end: LayoutBoundary) {
		edgeView.setLaidOutPoints(layout(edgeView, graphView, begin, end), compact = true)
	}

	/** ---- [OrthoEdgeViewLayouter] */

	private fun createFallbackSolution(begin: Point2D, end: Point2D): List<Point2D> = listOf(begin, end)

	/** Compares two [Solution]s in respect of the original [EdgeView] for which they solve the layout problem.*/
	private class SolutionEvaluator(private val edgeView: EdgeView<*>?) : Comparator<Solution> {

		override fun compare(a: Solution, b: Solution): Int {
			// First priority: Always prefer non-counter-directive solutions
			if (a.isCounterDirective != b.isCounterDirective) {
				// Workaround for Kotlin Bug KT-19177
				//return s1.isCounterDirective.compareTo(s2.isCounterDirective)
				return if (!a.isCounterDirective && b.isCounterDirective) -1
				else if (a.isCounterDirective && !b.isCounterDirective) 1 else 0
			}

			// Never run over a pin end or along another net, which would look connected; avoid running through components
			if (a.score.pinHits != b.score.pinHits) {
				return a.score.pinHits.compareTo(b.score.pinHits)
			}
			if (a.score.netConflicts != b.score.netConflicts) {
				return a.score.netConflicts.compareTo(b.score.netConflicts)
			}
			if (a.score.bodyCrossings != b.score.bodyCrossings) {
				return a.score.bodyCrossings.compareTo(b.score.bodyCrossings)
			}

			// Smaller number of points
			val sizeCompare = a.polyline.size.compareTo(b.polyline.size)
			if (sizeCompare != 0) {
				return sizeCompare
			}

			if (a.score.overlaps != b.score.overlaps) {
				return a.score.overlaps.compareTo(b.score.overlaps)
			}

			if (a.score.intersections != b.score.intersections) {
				return a.score.intersections.compareTo(b.score.intersections)
			}

			if (a.score.crowding != b.score.crowding) {
				return a.score.crowding.compareTo(b.score.crowding)
			}

			if (edgeView != null) {
				// Smaller number of direction differences compared to original EdgeView
				val directionCompare = countDirectionDiff(a.polyline).compareTo(countDirectionDiff(b.polyline))
				if (directionCompare != 0) {
					return directionCompare
				}
			}

			return a.score.length.compareTo(b.score.length)
		}

		private fun countDirectionDiff(polyline: CompactablePolyline): Int {
			var directionDiff = 0
			val origDir = edgeView!!.getSegmentDirection(0)
			if (origDir != null) {
				if (polyline.getSegmentDirection(0) != origDir) {
					directionDiff++
				}
			}
			val destDir = edgeView.getSegmentDirection(edgeView.segmentPointCount - 2)
			if (destDir != null) {
				if (polyline.getSegmentDirection(polyline.size - 2) != destDir) {
					directionDiff++
				}
			}

			return directionDiff
		}
	}

	private fun createSolutions(
		solutions: MutableList<Solution>,
		begin: LayoutBoundary,
		end: LayoutBoundary,
		beginStub: Double,
		endStub: Double,
		layoutSupplier: (Point2D, Point2D) -> Collection<List<Point2D>>
	) {
		val product = Pair.cartesianProduct(begin.directions.ifEmpty { Direction.ALL }, end.directions.ifEmpty { Direction.ALL })
		for (pair in product) {
			val pointList = createPointList(begin.point, pair.first, if (begin.isPort) beginStub else 0.0, end.point, pair.second, if (end.isPort) endStub else 0.0)

			val layouts = layoutSupplier(pointList[1], pointList[2])
			layouts.forEach { layout ->
				val pl = pointList.toMutableList()
				pl.addAll(2, layout)
				val polyline = CompactablePolyline(pl)
				polyline.compact()
				if (polyline.isOrthogonal) {
					solutions.add(Solution(polyline, pair.first, begin.isPort, pair.second, end.isPort))
				}
			}
		}
	}

	private data class Solution(
		val polyline: CompactablePolyline,
		val beginDir: Direction,
		val isBeginPort: Boolean,
		val endDir: Direction,
		val isEndPort: Boolean,
		var score: LayoutObstacles.Score = LayoutObstacles.Score.ZERO
	) {
		val isCounterDirective: Boolean
			get() {
				if (isBeginPort && polyline.getSegmentDirection(0) != beginDir) {
					return true
				}
				if (isEndPort && polyline.getSegmentDirection(polyline.size - 2) != endDir) {
					return true
				}
				return false
			}
	}

	private val beginDirectionsA: Set<Direction> get() = Direction.VERTICAL
	private val endDirectionsA: Set<Direction> get() = Direction.HORIZONTAL

	/** Lower left corner. */
	private fun createA(p1: Point2D, p2: Point2D): Collection<List<Point2D>> = listOf(listOf(Point2D(p1.x, p2.y)))

	private val beginDirectionsB: Set<Direction> get() = Direction.HORIZONTAL
	private val endDirectionsB: Set<Direction> get() = Direction.VERTICAL

	/** Upper right corner. */
	private fun createB(p1: Point2D, p2: Point2D): Collection<List<Point2D>> = listOf(listOf(Point2D(p2.x, p1.y)))

	private val beginDirectionsC: Set<Direction> get() = Direction.VERTICAL
	private val endDirectionsC: Set<Direction> get() = Direction.VERTICAL

	/** Horizontally in the middle of the two points, see [createMiddle]. */
	private fun createC(p1: Point2D, p2: Point2D, snapper: Snapper?, obstacles: LayoutObstacles): Collection<List<Point2D>> =
		createMiddle(p1, p2, horizontal = true, snapper, obstacles)

	private val beginDirectionsD: Set<Direction> get() = Direction.HORIZONTAL
	private val endDirectionsD: Set<Direction> get() = Direction.HORIZONTAL

	/** Vertically in the middle of the two points, see [createMiddle]. */
	private fun createD(p1: Point2D, p2: Point2D, snapper: Snapper?, obstacles: LayoutObstacles): Collection<List<Point2D>> =
		createMiddle(p1, p2, horizontal = false, snapper, obstacles)

	/**
	 * Creates the corners of a middle segment between [p1] and [p2]: [horizontal] at a y coordinate, or vertical at an
	 * x coordinate. Prefers the middle; if that runs over pins, through components or along other wires, tries
	 * displacements on both sides, keeping a grid step of space to parallel wires if possible, and routes around
	 * components that are in the way.
	 */
	private fun createMiddle(p1: Point2D, p2: Point2D, horizontal: Boolean, snapper: Snapper?, obstacles: LayoutObstacles): Collection<List<Point2D>> {
		val from = if (horizontal) p1.y else p1.x
		val to = if (horizontal) p2.y else p2.x
		val middle = from + 0.5 * (to - from)
		val create = { at: Double -> createMiddleImpl(p1, p2, at, horizontal, snapper) }
		val simpleSolution = create(middle)
		val withStubs = { layout: List<Point2D> -> listOf(p1, layout[0], layout[1], p2) }
		val isClear = { layout: List<Point2D>, wireClearance: Double -> obstacles.isClear(withStubs(layout), 0, 3, null) && (!useAdvancedLayout || obstacles.isClear(layout, 0, 1, wireClearance)) }

		val solutions = mutableListOf<List<Point2D>>()
		val displacementSpaceHalf = (abs(to - from) - 2 * END_LENGTH).coerceAtLeast(0.0) / 2
		val canDisplace = useAdvancedLayout && displacementSpaceHalf >= DISPLACEMENT
		val direction = if (to >= from) 1.0 else -1.0
		// Keep space to parallel wires if possible, else just don't overlap them
		for (clearance in if (useAdvancedLayout) listOf(CLEARANCE, Polyline.OVERLAPS_SIZE.toDouble()) else listOf(0.0)) {
			if (isClear(simpleSolution, clearance)) {
				return listOf(simpleSolution)
			}
			if (!canDisplace) continue
			// The first clear displacement on each side
			for (side in listOf(direction, -direction)) {
				var d = side * DISPLACEMENT
				while (abs(d) <= displacementSpaceHalf) {
					val layout = create(middle + d)
					if (isClear(layout, clearance)) {
						solutions.add(layout)
						break
					}
					d += side * DISPLACEMENT
				}
			}
			if (solutions.isNotEmpty()) {
				return solutions
			}
		}

		// Around components in the way: just before and after them
		obstacles.blockedSpan(p1.x, p1.y, p2.x, p2.y, alongY = horizontal)?.let { (low, high) ->
			solutions.add(createOutside(p1, p2, low - DISPLACEMENT, -1.0, horizontal, snapper))
			solutions.add(createOutside(p1, p2, high + DISPLACEMENT, 1.0, horizontal, snapper))
		}

		solutions.add(simpleSolution)
		return solutions
	}

	/** Like [createMiddleImpl] at [at], moved further in [direction] if snapping moved it back. */
	private fun createOutside(p1: Point2D, p2: Point2D, at: Double, direction: Double, horizontal: Boolean, snapper: Snapper?): List<Point2D> {
		val layout = createMiddleImpl(p1, p2, at, horizontal, snapper)
		val snapped = if (horizontal) layout[0].y else layout[0].x
		return if ((snapped - at) * direction < 0) createMiddleImpl(p1, p2, at + direction * DISPLACEMENT, horizontal, snapper) else layout
	}

	private fun createMiddleImpl(p1: Point2D, p2: Point2D, at: Double, horizontal: Boolean, snapper: Snapper?): List<Point2D> =
		if (horizontal) {
			listOf(snapY(snapper, Point2D(p1.x, at)), snapY(snapper, Point2D(p2.x, at)))
		} else {
			listOf(snapX(snapper, Point2D(at, p1.y)), snapX(snapper, Point2D(at, p2.y)))
		}

	private fun snapX(snapper: Snapper?, point: Point2D): Point2D {
		if (snapper != null) {
			val result = SnapResult()
			snapper.snapX(point.x, result)
			return point.add(result.dx, 0.0)
		}
		return point
	}

	private fun snapY(snapper: Snapper?, point: Point2D): Point2D {
		if (snapper != null) {
			val result = SnapResult()
			snapper.snapY(point.y, result)
			return point.add(0.0, result.dy)
		}
		return point
	}

	/** The begin and end points with the stubs of [beginStub] and [endStub] length that the route keeps straight there. */
	private fun createPointList(
		beginPoint: Point2D, beginDir: Direction, beginStub: Double,
		endPoint: Point2D, endDir: Direction, endStub: Double
	): MutableList<Point2D> {
		val list = mutableListOf<Point2D>()
		list.add(beginPoint)
		list.add(Point2D(beginPoint.x + beginDir.dx * beginStub, beginPoint.y + beginDir.dy * beginStub))
		list.add(Point2D(endPoint.x - endDir.dx * endStub, endPoint.y - endDir.dy * endStub))
		list.add(endPoint)
		return list
	}
}