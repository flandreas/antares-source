package io.antarescircuit.jabbah.graph.view.graph

import io.antarescircuit.jabbah.base.event.MouseEvent
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.Drawable
import io.antarescircuit.jabbah.draw.InputEventHandler
import io.antarescircuit.jabbah.draw.container.DrawableBagInputEventHandler
import io.antarescircuit.jabbah.edit.EditInputEventContext
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.connect.*
import io.antarescircuit.jabbah.graph.view.connect.highlight.ConnectionPointHighlighter
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.graph.view.port.PortView

/**
 * Intercepts [MouseEvent][MouseEvent] on [VerticeView] in order to forward them to the injected connectors.
 *
 * This reliefs [VerticeView] implementations from the burden of providing constructor injection parameters
 * for all kinds of connectors and possibly lots of other objects to inject.
 */
class GraphViewInputEventHandler<T : GraphElementView<*>>(
	private val dslOutputToInputOrEdgeConnector: OutputToInputOrEdgeConnector = GraphViewModule.outputToInputOrEdgeConnector,
	private val dslInputToOutputOrEdgeConnector: InputToOutputOrEdgeConnector = GraphViewModule.inputToOutputOrEdgeConnector,
	private val reconnectOriginConnector: ReconnectOriginConnector = GraphViewModule.reconnectOriginConnector,
	private val reconnectDestinationConnector: ReconnectDestinationConnector = GraphViewModule.reconnectDestinationConnector,
	private val edgeToPortOrEdgeConnector: EdgeToPortOrEdgeConnector = GraphViewModule.edgeToPortOrEdgeConnector
) : DrawableBagInputEventHandler<T, EditInputEventContext>() {

	fun graphElementViewRemoved() {
		ConnectionPointHighlighter.removePortViewHighlight()
	}

	/** Pins take precedence over wires running over or ending at them, so that a drag from a pin always starts a wire. */
	override fun getDrawableAt(location: Point2D): Drawable? {
		val graphView = drawableBag as GraphView
		if (graphView.location != Point2D.ZERO || graphView.rotation != Rotation.R0) return super.getDrawableAt(location)
		(WireTargets.portViewAt(graphView, location)?.owner as? VerticeView<*>)?.let { return it }
		val drawable = super.getDrawableAt(location)
		return branchingPinOnWire(drawable, location)?.owner as? VerticeView<*> ?: drawable
	}

	/** The pin of [vertice] at [location], also on its wire next to it (see [branchingPinOnWire]). */
	private fun pinAt(vertice: VerticeView<*>, location: Point2D): PortView<*>? =
		vertice.getPortViewAtConnectionPoint(location)
			?: branchingPinOnWire(super.getDrawableAt(location), location)?.takeIf { it.owner === vertice }

	/** The pin a press at [location] on its wire [drawable] next to it branches from, see [WireTargets.pinOfWireNear]. */
	private fun branchingPinOnWire(drawable: Drawable?, location: Point2D): PortView<*>? {
		val edgeView = drawable as? EdgeView<*> ?: return null
		return WireTargets.pinOfWireNear(edgeView, location)?.takeIf { WireTargets.branchNearPort(edgeView, it) != null }
	}

	override fun handlerOfDrawable(drawable: Drawable, context: EditInputEventContext): InputEventHandler<EditInputEventContext> {

		if (!context.view.canvas.hasFocus) {
			// Bug #1082: Connectors can lead to errors when requesting focus first leads to loosing focus by another component.
			// If the other component is e.g. a property editor, an interfering state change might occur.
			return super.handlerOfDrawable(drawable, context)
		}

		if (drawable is VerticeView<*>) {
			pinAt(drawable, context.location)?.let { portView ->
				if (portView.port.isConnected && context.mouseEvent?.isAltDown == true) {
					val edgeView = (drawableBag as GraphView).getEdgeView(portView.port)
					if (edgeView?.origin?.portView === portView) {
						reconnectOriginConnector.useFor(edgeView, context)
						return reconnectOriginConnector.handler
					} else if (edgeView?.destination?.portView === portView) {
						reconnectDestinationConnector.useFor(edgeView, context)
						return reconnectDestinationConnector.handler
					}
				} else if (portView.port.isConnected) {
					// A new wire from a connected pin branches off its wire next to it
					val edgeView = (drawableBag as GraphView).getEdgeView(portView.port)
					val branched = edgeView?.let { WireTargets.branchNearPort(it, portView)?.first }
					if (branched != null) {
						edgeToPortOrEdgeConnector.useFor(branched, context, portView)
						return edgeToPortOrEdgeConnector.handler
					}
				} else {
					if (portView.port.portType.isOutput) {
						dslOutputToInputOrEdgeConnector.useFor(drawable, context)
						return dslOutputToInputOrEdgeConnector.handler
					} else if (portView.port.portType.isInput) {
						dslInputToOutputOrEdgeConnector.useFor(drawable, context)
						return dslInputToOutputOrEdgeConnector.handler
					}
				}
			}
		}

		return super.handlerOfDrawable(drawable, context)
	}
}