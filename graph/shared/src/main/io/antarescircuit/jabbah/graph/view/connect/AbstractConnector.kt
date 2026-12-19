package io.antarescircuit.jabbah.graph.view.connect

import io.antarescircuit.jabbah.graph.view.net.edge.EdgeRouteRecorder
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.Command
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.StateMachineInputEventHandler
import io.antarescircuit.jabbah.draw.graphics.Cursor
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.edit.EditInputEventContext
import io.antarescircuit.jabbah.edit.model.ComponentMessage
import io.antarescircuit.jabbah.edit.model.ComponentMessageType
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.EdgeViewSnapLocatorResult
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.connect.highlight.ConnectionPointHighlighter
import io.antarescircuit.jabbah.graph.view.connect.highlight.ConnectionPointHighlighter.displayPortViewHighlight
import io.antarescircuit.jabbah.graph.view.net.edge.EdgeViewEndpointType
import io.antarescircuit.jabbah.graph.view.net.edge.EdgeViewEndpointType.ORIGIN
import io.antarescircuit.jabbah.graph.view.port.PortView

/**
 * A base class of connectors that support dragging an endpoint of an [EdgeView] around.
 */
abstract class AbstractConnector(
	protected val draggedEndpointType: EdgeViewEndpointType
) {

	abstract val handler : StateMachineInputEventHandler<EditInputEventContext>

	/** The [EdgeView] whose endpoint is being dragged, `null` before mouse has been pressed */
	protected var edgeView: EdgeView<Any>? = null

	/** The found target [PortView], if any. */
	var targetPortView: PortView<*>? = null

	/** The found target [EdgeView], if any. */
	protected var targetEdgeView: EdgeView<*>? = null

	protected var targetEdgeViewSegmentIndex: Int? = null

	/**
	 * The [PortView] of [targetEdgeView] if the pointer is on that already connected pin: the new wire then joins
	 * its wire next to it.
	 */
	private var targetConnectedPortView: PortView<*>? = null

	/** Records the routes that the wires get from the connection being made, see [commitKeepingRoutes]. */
	private var routeRecording: (() -> Command?)? = null

	/** Starts recording the routes of the wires before the connection's transaction begins, see [commitKeepingRoutes]. */
	protected fun recordRoutes(editor: Editor) {
		routeRecording = EdgeRouteRecorder.begin(editor)
	}

	/**
	 * Commits the connection's transaction with the routes its wires got, so that a redo, which lays them out in one
	 * step against what is there then, ends with the same routes, like a drag's Move (see [EdgeRouteRecorder]).
	 */
	protected fun commitKeepingRoutes(editor: Editor) {
		routeRecording?.invoke()?.let { editor.commandManager.register(it) }
		routeRecording = null
		editor.commandManager.commitTransaction()
	}

	protected open fun reset() {
		edgeView = null
		targetPortView = null
		targetEdgeView = null
		targetEdgeViewSegmentIndex = null
		targetConnectedPortView = null
	}

	/**
	 * Returns the wire to which the dragged end connects at the pointer: the wire of an already connected pin there,
	 * else the wire nearest the pointer. Sets [targetConnectedPortView].
	 */
	private fun findTargetEdgeView(context: EditInputEventContext, preferred: EdgeView<*>? = null): EdgeView<*>? {
		val graphView = context.drawingView.drawing as GraphView
		WireTargets.portViewAt(graphView, context.location)?.let { pv ->
			val ev = if (pv.port.isConnected) graphView.getEdgeView(pv.port) else null
			targetConnectedPortView = if (ev != null && ev.model !== edgeView?.model) pv else null
			return if (targetConnectedPortView != null) ev else null
		}
		targetConnectedPortView = null
		// Also where the dragged end snaps to, so that it never ends on a wire without connecting to it
		return WireTargets.edgeViewAt(graphView, context.location, edgeView?.model, preferred)
			?: WireTargets.edgeViewAt(graphView, snappedLocation(context), edgeView?.model, preferred)
	}

	/** The grid point that the dragged end snaps to at the pointer. */
	private fun snappedLocation(context: EditInputEventContext): Point2D =
		context.location.add(context.editor.snapManager.snap(context.x, context.y))

	/** Snaps the dragged end to [targetEdgeView]: next to [targetConnectedPortView], or at the pointer but off crossings. */
	protected fun snapTargetEdgeView(context: EditInputEventContext): EdgeViewSnapLocatorResult? {
		val target = targetEdgeView ?: return null
		val outgoing = draggedEndpointType == ORIGIN
		targetConnectedPortView?.let { return WireTargets.branchPointNearPort(target, it, outgoing, clearOfOtherNets = true, ignoredEdgeView = edgeView) }
		val location = if (target.contains(context.location)) context.location else snappedLocation(context)
		val result = target.snap(location.x, location.y, outgoing, context.editor.snapManager) ?: return null
		return WireTargets.avoidCrossing(context.drawingView.drawing as GraphView, target, edgeView, result, location, outgoing)
	}

	protected fun displayPortViewHighlight(context: EditInputEventContext, location: Point2D, alternativeView: Boolean = false) {
		displayPortViewHighlight(context.drawingView, location, alternativeView)
		context.view.setCursor(Cursor.CROSSHAIR)
	}

	protected fun removePortViewHighlight(context: EditInputEventContext) {
		ConnectionPointHighlighter.removePortViewHighlight()
		context.editor.snapManager.done()
	}

	protected fun moveEdgeViewEndpoint(context: EditInputEventContext) {
		if (targetPortView == null) {
			val snap = context.editor.snapManager.snap(context.x, context.y)
			draggedEndpointType.moveTo(edgeView!!, context.location.add(snap))
			edgeView?.validate()
		}
	}

	protected fun insideTargetPortView(type: EdgeViewEndpointType, context: EditInputEventContext): Boolean {
		val graphView = context.drawingView.drawing as GraphView
		val pv = WireTargets.portViewAt(graphView, context.location)
			?: if (WireTargets.edgeViewAt(graphView, context.location, edgeView?.model) != null) null
			else WireTargets.pinNearInBody(graphView, context.location) { type.canConnectTo(it.port, edgeView!!.net!!, graphView) }
		if (pv == null || pv.port.isConnected || !pv.connectable || !type.canConnectTo(pv.port, edgeView!!.net!!, graphView)) {
			clearTargetPortView()
			return false
		}

		targetPortView = pv

		return true
	}

	protected fun insideDenyingPortView(type: EdgeViewEndpointType, context: EditInputEventContext): Boolean {
		val pv = WireTargets.portViewAt(context.drawingView.drawing as GraphView, context.location)
		if (pv == null || pv.port.isConnected || type.canConnectTo(pv.port, edgeView!!.net!!, context.drawingView.drawing as GraphView)) {
			clearTargetPortView()
			return false
		}

		targetPortView = pv

		type.canConnectTo(pv.port, edgeView!!.net!!, context.drawingView.drawing as GraphView)

		return true
	}

	protected fun snapToTargetPortView(context: EditInputEventContext) {
		// Start highlighting current destination PortView
		val connPointAbs = targetPortView!!.owner!!.getPortConnectionPoint(targetPortView!!.port)
		displayPortViewHighlight(context.drawingView, connPointAbs)

		// Snap EdgeView end to connection point
		draggedEndpointType.moveTo(edgeView!!, Point2D(connPointAbs.x, connPointAbs.y))

		// Layout EdgeView
		val direction = draggedEndpointType.getDirectionForPortView(targetPortView!!)
		draggedEndpointType.layout(edgeView!!, setOf(direction))

		edgeView?.validate()
	}

	protected fun snapToDenyingPortView(context: EditInputEventContext) {
		val connPointAbs = targetPortView!!.owner!!.getPortConnectionPoint(targetPortView!!.port)
		displayPortViewHighlight(context.drawingView, connPointAbs, highlight = DrawModule.properties.get(PortView.PROP_CONNECT_DENY))

		// Snap EdgeView end to connection point
		draggedEndpointType.moveTo(edgeView!!, Point2D(connPointAbs.x, connPointAbs.y))

		// Don't layout EdgeView
	}

	protected fun clearTargetPortView() {
		targetPortView = null
	}

	protected fun insideTargetEdgeView(type: EdgeViewEndpointType, context: EditInputEventContext): Boolean {
		val destEdgeView = findTargetEdgeView(context)
		if (destEdgeView == null || !canConnectTo(type, destEdgeView, context.drawingView.drawing as GraphView) || !canSnapTo(destEdgeView, context)) {
			clearTargetEdgeView()
			return false
		}

		clearTargetPortView()
		targetEdgeView = destEdgeView

		return true
	}

	protected fun insideCurrentTargetEdgeView(context: EditInputEventContext): Boolean {
		if (targetEdgeView == null) {
			clearTargetEdgeView()
			return false
		}

		val current = targetEdgeView
		// Keeps the last snap location while the pointer stays on the wire, e.g. moving over a junction
		return findTargetEdgeView(context, current) === current
	}

	protected fun insideTargetEdgeView(context: EditInputEventContext): Boolean {
		val destEdgeView = findTargetEdgeView(context)
		if (destEdgeView == null || !canConnectTo(destEdgeView, context.drawingView.drawing as GraphView) || !canSnapTo(destEdgeView, context)) {
			clearTargetEdgeView()
			return false
		}

		clearTargetPortView()
		targetEdgeView = destEdgeView

		return true
	}

	protected open fun canConnectTo(type: EdgeViewEndpointType, edgeView: EdgeView<out Any>, graphView: GraphView): Boolean {
		return true
	}

	private fun canConnectTo(edgeView: EdgeView<out Any>, graphView: GraphView): Boolean {
		return this.edgeView?.net?.canConnectTo(edgeView.net!!, graphView) ?: false
	}

	protected fun snapToTargetEdgeView(context: EditInputEventContext) {
		snapTargetEdgeView(context)?.let { snapResult ->
			targetEdgeViewSegmentIndex = snapResult.segmentIndex
			displayPortViewHighlight(context.drawingView, snapResult.location)
			draggedEndpointType.moveTo(edgeView!!, snapResult.location)
			draggedEndpointType.layout(edgeView!!, snapResult.directions)
			edgeView!!.layout
		}
	}

	protected fun insideDenyingEdgeView(type: EdgeViewEndpointType, context: EditInputEventContext): Boolean {
		val destEdgeView = findTargetEdgeView(context)
		if (destEdgeView == null || canConnectTo(type, destEdgeView, context.drawingView.drawing as GraphView)) {
			clearTargetEdgeView()
			return false
		}

		clearTargetPortView()
		targetEdgeView = destEdgeView

		return true
	}

	protected fun insideDenyingEdgeView(context: EditInputEventContext): Boolean {
		val destEdgeView = findTargetEdgeView(context)
		if (destEdgeView == null || canConnectTo(destEdgeView, context.drawingView.drawing as GraphView)) {
			clearTargetEdgeView()
			return false
		}
		clearTargetPortView()
		targetEdgeView = destEdgeView
		return true
	}

	protected fun snapToDenyingEdgeView(context: EditInputEventContext) {
		snapTargetEdgeView(context)?.let { snapResult ->
			targetEdgeViewSegmentIndex = snapResult.segmentIndex
			displayPortViewHighlight(context.drawingView, snapResult.location, highlight = DrawModule.properties.get(PortView.PROP_CONNECT_DENY))
			draggedEndpointType.moveTo(edgeView!!, snapResult.location)
			// Don't lay out EdgeView
		}
	}

	private fun clearTargetEdgeView() {
		targetEdgeView = null
		targetConnectedPortView = null
	}

	/** Whether the dragged end can snap to [ev] at the pointer, so that a release would connect. */
	private fun canSnapTo(ev: EdgeView<*>, context: EditInputEventContext): Boolean {
		val previous = targetEdgeView
		targetEdgeView = ev
		val result = snapTargetEdgeView(context) != null
		targetEdgeView = previous
		return result
	}

	protected fun postConnectorErrorMessage(e: Exception) {
		BaseModule.eventBus.post(
			ComponentMessage(
				ComponentMessageType.Error,
				null,
				"graph.tool.connector.error.text",
				e.message ?: e::class.simpleName
			)
		)
	}
}