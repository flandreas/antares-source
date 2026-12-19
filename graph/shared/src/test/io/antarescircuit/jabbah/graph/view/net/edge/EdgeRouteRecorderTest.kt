package io.antarescircuit.jabbah.graph.view.net.edge

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.module.EditModule
import io.antarescircuit.jabbah.graph.view.AbstractInputEventHandlerTest
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import kotlin.test.Test
import kotlin.test.assertEquals

class EdgeRouteRecorderTest : AbstractInputEventHandlerTest() {

	@Test
	fun shouldEndRedoneAndReplayedMovesWithTheDraggedRoutes() {
		val edgeView = GraphViewModule.graphViewConnectService.addConnection<Boolean>(builder.graphView, v1, v2)
		val id = edgeView.id
		editor.commandManager.reset()

		// A drag: v2 moves, and its wire ends with a route that depends on the drag's path
		val end = EdgeRouteRecorder.begin(editor)
		val offset = Point2D(0, 60)
		v2.moveBy(offset.x, offset.y)
		val points = edgeView.polyline.getPoints(0, edgeView.polyline.pointsCount).toList()
		val dragged = listOf(points.first(), points.first().addX(30.0), Point2D(points.first().x + 30, points.last().y), points.last())
		edgeView.setLaidOutPoints(dragged, compact = false)
		EditModule.drawingAppService.move(listOf(v2), offset, editor, register = true, result = end)

		fun route() = (editor.drawing.getWithId(id) as EdgeView<*>).let { it.polyline.getPoints(0, it.polyline.pointsCount).toList() }
		editor.commandManager.undo()
		editor.commandManager.redo()
		assertEquals(dragged, route())
	}
}
