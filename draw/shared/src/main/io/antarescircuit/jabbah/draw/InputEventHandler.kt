package io.antarescircuit.jabbah.draw

import io.antarescircuit.jabbah.base.event.Button
import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.KeyEventType
import io.antarescircuit.jabbah.base.event.MouseEventType
import io.antarescircuit.jabbah.base.state.StateMachine
import io.antarescircuit.jabbah.base.state.UnhandledEventBehaviour.Strict

/**
 * Handles mouse and key inputs that are targeted at a [Drawable] in a [View].
 *
 * All [InputEventHandler] methods return the [InputEventHandler] that should receive the next mouse input,
 * or `null` if the next recipient cannot be determined.
 */
interface InputEventHandler<in T : InputEventContext> {

	/** A logical click recognized on release by the input dispatcher, independent of native click events. */
    fun mouseClicked(context: T): InputEventHandler<T>?

    fun mouseMoved(context: T): InputEventHandler<T>?

    fun mousePressed(context: T): InputEventHandler<T>?

    fun mouseDragged(context: T): InputEventHandler<T>?

    fun mouseReleased(context: T): InputEventHandler<T>?

    fun keyPressed(context: T): InputEventHandler<T>?

    fun keyReleased(context: T): InputEventHandler<T>?
}

/**
 * An empty implementation of the [InputEventHandler] interface whose methods do nothing and return `null`,
 * or forward to an optional successor being part of a chain of responsibility.
 *
 * @param successor the optional successor to which events are forwarded
 */
open class InputEventHandlerAdapter<in T : InputEventContext>(
	private val successor: (T) -> InputEventHandler<T>? = {null}
) : InputEventHandler<T> {

    companion object {
        val EMPTY_HANDLER = InputEventHandlerAdapter<InputEventContext>()
    }

    override fun mouseClicked(context: T): InputEventHandler<T>? {
        return successor(context)?.mouseClicked(context)
    }

    override fun mouseMoved(context: T): InputEventHandler<T>? {
        return successor(context)?.mouseMoved(context)
    }

    override fun mousePressed(context: T): InputEventHandler<T>? {
        return successor(context)?.mousePressed(context)
    }

    override fun mouseDragged(context: T): InputEventHandler<T>? {
        return successor(context)?.mouseDragged(context)
    }

    override fun mouseReleased(context: T): InputEventHandler<T>? {
        return successor(context)?.mouseReleased(context)
    }

    override fun keyPressed(context: T): InputEventHandler<T>? {
        return successor(context)?.keyPressed(context)
    }

    override fun keyReleased(context: T): InputEventHandler<T>? {
        return successor(context)?.keyReleased(context)
    }
}

/**
 * Implements [InputEventHandler] logic using the specified non-strict [StateMachine],
 * forwarding unhandled events to an optional successor [InputEventHandler].
 *
 * A mouse move that leaves the [StateMachine] in its [idleState] is passed on as well, so that the caller offers it
 * to whatever is under the pointer now: e.g. a move from one pin straight onto another hands over to the new pin.
 */
class StateMachineInputEventHandler<T : InputEventContext>(
	val sm: StateMachine<T>,
	val successor: InputEventHandler<T>? = null,
	private val idleState: String? = null
) : InputEventHandler<T> {

	companion object {
		val mouseMoved: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.MOVED }
		val mouseDragged: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.DRAGGED }
		val mouseLeftPressed: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.PRESSED && it.mouseEvent.isLeftButtonDown }
		val mouseLeftReleased: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.RELEASED && it.mouseEvent.isLeftButtonDown }
		val mouseLeftClicked: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.CLICKED && it.mouseEvent.isLeftButtonDown }
		val mouseLeftSingleClicked: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.CLICKED && it.mouseEvent.isLeftButtonDown && it.mouseEvent.clickCount != 2 }
		val mouseLeftDoubleClicked: (InputEventContext) -> Boolean = { it.mouseEvent?.type == MouseEventType.CLICKED && it.mouseEvent.isLeftButtonDown && it.mouseEvent.clickCount == 2 }

		val keyReleased: (InputEventContext) -> Boolean = { it.keyEvent?.type == KeyEventType.RELEASED }
		val escapePressed: (InputEventContext) -> Boolean = { it.keyEvent?.type == KeyEventType.PRESSED && it.keyEvent.key == KeyEvent.VK_ESCAPE}
		val altPressed: (InputEventContext) -> Boolean = { it.keyEvent?.type == KeyEventType.PRESSED && it.keyEvent.key == KeyEvent.VK_ALT}

		val altReleased: (InputEventContext) -> Boolean = { it.keyEvent?.type == KeyEventType.RELEASED && it.keyEvent.key == KeyEvent.VK_ALT}
	}

	init {
		if (sm.behaviour == Strict)  {
			throw IllegalArgumentException("StateMachine must not be strict")
		}
	}

	override fun mouseClicked(context: T): InputEventHandler<T>? {
		if (context.mouseEvent?.button != Button.BUTTON1) {
			// Especially ignore left-mouse clicks (open context menu) while StateMachines are active
			return this
		}
		return if (sm.handle(context)) this else successor?.mouseClicked(context)
	}

	override fun mouseMoved(context: T): InputEventHandler<T>? {
		return if (sm.handle(context) && (idleState == null || sm.currentState.name != idleState)) this else successor?.mouseMoved(context)
	}

	override fun mousePressed(context: T): InputEventHandler<T>? {
		return if (sm.handle(context)) this else successor?.mousePressed(context)
	}

	override fun mouseDragged(context: T): InputEventHandler<T>? {
		return if (sm.handle(context)) this else successor?.mouseDragged(context)
	}

	override fun mouseReleased(context: T): InputEventHandler<T>? {
		return if (sm.handle(context)) this else successor?.mouseReleased(context)
	}

	override fun keyPressed(context: T): InputEventHandler<T>? {
		return if (sm.handle(context)) this else successor?.keyPressed(context)
	}

	override fun keyReleased(context: T): InputEventHandler<T>? {
		return if (sm.handle(context)) this else successor?.keyReleased(context)
	}
}
