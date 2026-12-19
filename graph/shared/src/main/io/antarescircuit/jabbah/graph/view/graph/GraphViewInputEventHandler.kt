package io.antarescircuit.jabbah.graph.view.graph

import io.antarescircuit.jabbah.base.event.MouseEvent
import io.antarescircuit.jabbah.base.event.MouseEventImpl
import io.antarescircuit.jabbah.base.event.MouseEventType
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.Drawable
import io.antarescircuit.jabbah.draw.InputEventHandler
import io.antarescircuit.jabbah.draw.InputEventHandlerAdapter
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
		return super.getDrawableAt(location)
	}

	private val branchOrSelectHandler = BranchOrSelectHandler()

	override fun handlerOfDrawable(drawable: Drawable, context: EditInputEventContext): InputEventHandler<EditInputEventContext> {

		if (!context.view.canvas.hasFocus) {
			// Bug #1082: Connectors can lead to errors when requesting focus first leads to loosing focus by another component.
			// If the other component is e.g. a property editor, an interfering state change might occur.
			return super.handlerOfDrawable(drawable, context)
		}

		if (drawable is VerticeView<*>) {
			drawable.getPortViewAtConnectionPoint(context.location)?.let { portView ->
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
					// A new wire dragged from a connected pin branches off its wire next to it; a click selects as usual.
					// If the wire is selected with more, a drag moves the selection.
					val edgeView = (drawableBag as GraphView).getEdgeView(portView.port)
					val selection = context.editor.view.selectionManager
					val movesSelection = edgeView != null && selection.selectionCount > 1 && selection.isSelected(edgeView)
					if (edgeView != null && !movesSelection && WireTargets.branchNearPort(edgeView, portView) != null) {
						branchOrSelectHandler.pin = portView
						return branchOrSelectHandler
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

		// A drag on a junction moves it, and one on a selected wire moves the selection
		if (drawable is EdgeView<*>) {
			WireTargets.branchingPinAt(drawable, context)?.let { pin ->
				branchOrSelectHandler.pin = pin
				return branchOrSelectHandler
			}
		}

		return super.handlerOfDrawable(drawable, context)
	}

	/**
	 * Handles a connected [pin] and its wires next to it: a click selects what is there (which the selection tool does
	 * on the press), a drag starts a new wire branching off next to the pin, see [WireTargets.branchNearPort].
	 */
	private inner class BranchOrSelectHandler : InputEventHandlerAdapter<EditInputEventContext>() {

		lateinit var pin: PortView<*>

		private var press: EditInputEventContext? = null

		override fun mousePressed(context: EditInputEventContext): InputEventHandler<EditInputEventContext> {
			press = context
			return this
		}

		override fun mouseDragged(context: EditInputEventContext): InputEventHandler<EditInputEventContext>? {
			val start = press ?: return null
			press = null
			val edgeView = (drawableBag as GraphView).getEdgeView(pin.port) ?: return null
			val branched = WireTargets.branchNearPort(edgeView, pin)?.first ?: return null
			// The press selected the wire and prepared moving it: a new wire starts instead
			context.editor.dragManager.cancelDrag()
			context.editor.view.selectionManager.deselectAll()
			edgeToPortOrEdgeConnector.useFor(branched, start, pin)
			val connector = edgeToPortOrEdgeConnector.handler
			// The connector starts like after hovering the pin, at the press
			val mouse = start.mouseEvent!!
			connector.mouseMoved(EditInputEventContext(start.editor, MouseEventImpl(MouseEventType.MOVED, x = mouse.x, y = mouse.y), x = start.x, y = start.y))
			return connector.mousePressed(start)?.mouseDragged(context)
		}

		override fun mouseReleased(context: EditInputEventContext): InputEventHandler<EditInputEventContext>? {
			press = null
			return null
		}
	}
}