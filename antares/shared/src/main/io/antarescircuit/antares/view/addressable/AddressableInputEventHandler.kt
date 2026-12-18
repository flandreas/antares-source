package io.antarescircuit.antares.view.addressable

import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.InputEventContext
import io.antarescircuit.jabbah.draw.InputEventHandler
import io.antarescircuit.jabbah.draw.InputEventHandlerAdapter
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.DrawingView
import io.antarescircuit.jabbah.execution.actor.ActorInteractionContext
import io.antarescircuit.jabbah.execution.actor.ActorInteractionHandler
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.VerticeViewActorInteractionHandler

/** A component whose memory contents can be opened, like double-clicking it does (e.g. from a context menu). */
interface MemoryContentsOpener {
	fun openContents(view: DrawingView<GraphElementView<*>, GraphView>)
}

class AddressableInputEventHandler(
	private val eventBus: EventBus = BaseModule.eventBus,
	private val openRequestProvider: (view: DrawingView<GraphElementView<*>, GraphView>, newDesktopView: Boolean) -> OpenMemoryContentsRequest,
) {

	private val inputEventHandler = DoubleClickHandler()
	private val actorInteractionHandler = ActorHandler()

	fun <T : InputEventContext> getInputEventHandler(): InputEventHandler<T> = inputEventHandler

	fun getActorInteractionHandler(component: Component): ActorInteractionHandler {
		VerticeViewActorInteractionHandler.getInactiveInstance(component)
		return actorInteractionHandler
	}

	fun requestOpenMemoryContents(view: DrawingView<GraphElementView<*>, GraphView>, newDesktopView: Boolean) {
		eventBus.post(openRequestProvider(view, newDesktopView))
	}

	private inner class DoubleClickHandler : InputEventHandlerAdapter<InputEventContext>() {
		override fun mouseClicked(context: InputEventContext): InputEventHandler<InputEventContext>? {
			if (context.mouseEvent?.clickCount == 2 && context.mouseEvent?.isLeftButtonDown == true) {
				@Suppress("UNCHECKED_CAST")
				requestOpenMemoryContents(context.view as DrawingView<GraphElementView<*>, GraphView>, context.mouseEvent?.isAltDown == true)
				context.mouseEvent?.consumeEvent()
				return null
			}
			return super.mouseClicked(context)
		}
	}

	private inner class ActorHandler : VerticeViewActorInteractionHandler(openable = true) {
		override fun handleDoubleClick(context: ActorInteractionContext): InputEventHandler<ActorInteractionContext>? {
			@Suppress("UNCHECKED_CAST")
			requestOpenMemoryContents(context.view as DrawingView<GraphElementView<*>, GraphView>, context.mouseEvent?.isAltDown == true)
			context.mouseEvent?.consumeEvent()
			return null
		}
	}
}