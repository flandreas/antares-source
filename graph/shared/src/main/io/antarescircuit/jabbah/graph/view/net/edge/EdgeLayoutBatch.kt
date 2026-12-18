package io.antarescircuit.jabbah.graph.view.net.edge

import io.antarescircuit.jabbah.draw.drawable.Movable
import io.antarescircuit.jabbah.graph.view.GraphView

/**
 * Lays out wires once after moving several components together (see [Movable.moveScope]), instead of every time
 * one of their ends moves: against the final positions of all moved components, and with one [LayoutObstacles]
 * snapshot for all of them. Dragging a large selection stays fast this way.
 */
internal object EdgeLayoutBatch {

	private var depth = 0

	/** The layouts to update, with whether their origin and destination moved. */
	private val pending = LinkedHashMap<EdgeViewLayoutImpl, Pair<Boolean, Boolean>>()

	/** The snapshot shared by the layouts while flushing. */
	private var snapshot: LayoutObstacles? = null
	private var snapshotGraphView: GraphView? = null

	/** `true` while components are moved together and wire layouts are deferred. */
	val isActive: Boolean get() = depth > 0

	/**
	 * `true` while laying out the wires of a large selection that is being moved, which skips refinements of the
	 * routes so that dragging stays smooth (see [OrthoEdgeViewLayouter.layout]).
	 */
	var isLarge: Boolean = false
		private set

	/** From how many wires on a flush [isLarge] is `true`. */
	private const val LARGE = 24

	/** Runs [move], deferring the layouts of the wires it affects until it's done. */
	fun run(move: () -> Unit) {
		depth++
		try {
			move()
		} finally {
			depth--
			if (depth == 0) flush()
		}
	}

	/** Defers the layout of [layout] for its [origin] and/or [destination] that moved. */
	fun defer(layout: EdgeViewLayoutImpl, origin: Boolean, destination: Boolean) {
		val previous = pending[layout]
		pending[layout] = Pair(origin || previous?.first == true, destination || previous?.second == true)
	}

	/** Returns the obstacles in [graphView] for a layout: shared while flushing, else a new snapshot. */
	fun obstacles(graphView: GraphView): LayoutObstacles {
		snapshot?.let { if (snapshotGraphView === graphView) return it }
		return LayoutObstacles(graphView)
	}

	private fun flush() {
		try {
			while (pending.isNotEmpty()) {
				val layouts = pending.toList()
				pending.clear()
				isLarge = layouts.size >= LARGE
				for ((layout, ends) in layouts) {
					val graphView = layout.graphView ?: continue
					if (snapshotGraphView !== graphView) {
						snapshot = LayoutObstacles(graphView)
						snapshotGraphView = graphView
					}
					layout.layoutMoved(ends.first, ends.second)
					snapshot?.wireChanged(layout.edgeView)
				}
			}
		} finally {
			isLarge = false
			pending.clear()
			snapshot = null
			snapshotGraphView = null
		}
	}
}
