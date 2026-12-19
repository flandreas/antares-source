package io.antarescircuit.jabbah.graph.view.net.edge

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Command
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.MoveRecorder
import io.antarescircuit.jabbah.edit.command.AbstractCommand
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView

/**
 * Records the wires a drag re-routed. A drag lays them out at every step, each time starting from the last route,
 * while undo and redo replay the move in one step, which can give other routes (see [RestoreEdgeRoutesCommand]).
 */
object EdgeRouteRecorder : MoveRecorder {

	override fun begin(editor: Editor): () -> Command? {
		val graphView = editor.drawing as? GraphView ?: return { null }
		val before = graphView.getEdgeViews().associate { it.id to EdgeRoute(it) }
		return {
			val changed = graphView.getEdgeViews().map { EdgeRoute(it) }.filter { before[it.edgeViewId] != it }
			if (changed.isEmpty()) null else RestoreEdgeRoutesCommand(editor, changed)
		}
	}
}

/** The points of an [EdgeView] and whether the user adjusted them. */
data class EdgeRoute(val edgeViewId: Int, val points: List<Point2D>, val isAdjusted: Boolean) {
	constructor(edgeView: EdgeView<*>) : this(
		edgeView.id,
		edgeView.polyline.getPoints(0, edgeView.polyline.pointsCount).toList(),
		edgeView.layout.isAdjusted
	)
}

/** Gives wires the [routes] recorded after a drag, so that a replayed move ends exactly like the drag. */
class RestoreEdgeRoutesCommand(editor: Editor, private val routes: List<EdgeRoute>) :
	AbstractCommand("edit.command.move", editor) {

	override fun getDetailedDescription(): String = "${super.getDetailedDescription()} routes of ${routes.map { it.edgeViewId }}"

	override fun execute() {
		routes.forEach { route ->
			val edgeView = editor!!.drawing.getWithId(route.edgeViewId) as? EdgeView<*> ?: return@forEach
			edgeView.setLaidOutPoints(route.points, compact = false)
			edgeView.layout.isAdjusted = route.isAdjusted
		}
	}
}
