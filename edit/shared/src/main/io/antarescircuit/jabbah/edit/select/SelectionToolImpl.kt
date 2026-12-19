package io.antarescircuit.jabbah.edit.select

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.event.Button
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.event.EventHandler
import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.MouseEvent
import io.antarescircuit.jabbah.draw.InputEventHandler
import io.antarescircuit.jabbah.draw.graphics.Cursor
import io.antarescircuit.jabbah.draw.view.CurrentPanMethod
import io.antarescircuit.jabbah.draw.view.TooltipHandler
import io.antarescircuit.jabbah.edit.*
import io.antarescircuit.jabbah.edit.tool.ToolAdapter

/**
 * Standard implementation of a [SelectionTool].
 * Uses a [RubberBandHandler] for selecting multiple [Component]s at a time.
 */
class SelectionToolImpl(
	editor: Editor,
	override val rubberBandHandler: RubberBandHandler,
	private val eventBus: EventBus
) : ToolAdapter(editor), SelectionTool {

	companion object {
		private val LOG by logger(SelectionToolImpl::class)
	}

	/** The target [InputEventHandler] to which events are forwarded during complex interactions.*/
	private var target: InputEventHandler<EditInputEventContext>? = null

	/** Gateway to the tooltip system.*/
	private val tooltipHandler: TooltipHandler = TooltipHandler(eventBus)

	/** Used to re-establish [CommandManager.active] after being disabled during drag operations.*/
	private var commandManagerWasActive = false

	/** Whether the left mouse button is down after a press handled here. */
	private var mouseDown = false

	/** Set when Escape cancelled the drag in progress: the rest of it is ignored until the button is released. */
	private var dragCancelled = false

	private val preferencesChangedHandler: EventHandler<PreferencesChangedEvent> = {
		System.invokeLater {
			updateStatus()
		}
	}

	init {
		eventBus.register(PreferencesChangedEvent::class, preferencesChangedHandler)
	}

	/** ---- [Tool] interface */

	override fun activate() {
		editor.view.setCursor(Cursor.DEFAULT)
		updateStatus()
	}

	override fun deactivate() {
		mouseDown = false
		dragCancelled = false
		tooltipHandler.clear(editor.view)
		super.deactivate()
	}

	private fun updateStatus() {
		if (editor.currentTool === this) {
			Status.set(
				StatusType.Tool,
				"${Translations.getString("edit.tool.select.zoom.text")}. ${CurrentPanMethod.panMethod.description}"
			)
		}
	}

	override fun keyPressed(e: KeyEvent) {
		if (!editor.view.editable) {
			return
		}
		LOG.trace("keyPressed")
		val context = keyEventContext(e)
		if (e.key == KeyEvent.VK_ESCAPE && escape(context)) {
			return
		}
		if (target != null) {
			target = target?.keyPressed(context)
			return
		}
		if (editor.dragManager.isMoveKey(e) && editor.view.selectionManager.selectionCount > 0) {
			// Not while the mouse drags them: the drag's Move would count the nudge again
			if (!mouseDown) editor.dragManager.moveByKeyEvent(e)
		} else {
			editor.dragManager.keyPressed(context)
		}
	}

	/**
	 * Escape cancels the drag in progress (moving components or a rubber band), restoring what it changed, or else
	 * clears the selection. Other interactions, e.g. drawing a wire, handle Escape themselves. Returns whether
	 * Escape was handled here.
	 */
	private fun escape(context: EditInputEventContext): Boolean {
		if (mouseDown) {
			if (target === rubberBandHandler) {
				target = rubberBandHandler.keyPressed(context)
			} else if (target != null) {
				return false
			}
			editor.dragManager.cancelDrag()
			dragCancelled = true
			return true
		}
		if (target == null && editor.view.selectionManager.selectionCount > 0) {
			editor.view.selectionManager.deselectAll()
			return true
		}
		return false
	}

	override fun keyReleased(e: KeyEvent) {
		if (!editor.view.editable) {
			return
		}
		LOG.trace("keyReleased")
		val context = keyEventContext(e)
		editor.dragManager.keyReleased(context)
		target = target?.keyReleased(context)
	}

	override fun mouseClicked(e: MouseEvent, x: Double, y: Double) {
		tooltipHandler.clear(editor.view)
		if (!editor.view.editable) {
			return
		}

		LOG.trace("mouseClicked at $x,$y")
		if (target != null) {
			target = target?.mouseClicked(mouseEventContext(e, x, y))
			if (target != null) {
				return
			}
		}
		target = editor.view.getInputEventHandler(e).mouseClicked(mouseEventContext(e, x, y))
	}

	override fun mouseMoved(e: MouseEvent, x: Double, y: Double) {
		super<ToolAdapter>.mouseMoved(e, x, y)
		if (!editor.view.editable) {
			tooltipHandler.clear(editor.view)
			return
		}

		val context = mouseEventContext(e, x, y)
		if (target != null) {
			target = target?.mouseMoved(context)
			if (target != null) {
                tooltipHandler.handle(editor.view, editor.drawing, context)
                return
			}
		}
		target = editor.view.getInputEventHandler(e).mouseMoved(context)
		if (target == null) {
			updateCursor(editor.drawing.getDrawableAt(x, y))
		}
		tooltipHandler.handle(editor.view, editor.drawing, context)
	}

	override fun mousePressed(e: MouseEvent, x: Double, y: Double) {
		tooltipHandler.clear(editor.view)
		if (!editor.view.editable) {
			selectionLogic(e, x, y, allowRubberband = false)
			return
		}

		if (e.button != Button.BUTTON1) {
			return
		}

		LOG.trace("mousePressed at $x,$y")
		mouseDown = true
		dragCancelled = false

		// Deactivate undo/redo during drag actions to prevent the Drawing from being changed
		// while tools are operating on the Drawing

		commandManagerWasActive = editor.commandManager.active
		editor.commandManager.active = false

		if (target != null) {
			target = target?.mousePressed(mouseEventContext(e, x, y))
			if (target != null) {
				return
			}
		}

		commandManagerWasActive = true

		// Try to forward event to an interested [Drawable] in the [View]
		target = editor.view.getInputEventHandler(e).mousePressed(mouseEventContext(e, x, y))

		selectionLogic(e, x, y, allowRubberband = true)
	}

	private fun selectionLogic(e: MouseEvent, x: Double, y: Double, allowRubberband: Boolean) {
		if (CurrentPanMethod.panMethod.isActivatedByPressed(e)) {
			return
		}

		val component: Component? = editor.drawing.getDrawableAt(x, y)
		if (component != null) {
			val scope = mutableListOf(component)
			if (e.isMetaDown) {
				val buddies = mutableSetOf<Component>()
				component.collectSelectBuddies(editor.drawing, buddies)
				scope.addAll(buddies)
			}
			if (e.isShiftDown) {
				if (editor.view.selectionManager.isSelected(component)) {
					LOG.trace("Removing component from selection")
					editor.view.selectionManager.deselect(scope)
				} else {
					LOG.trace("Adding component to selection")
					editor.view.selectionManager.select(scope)
				}
			} else {
				if (!editor.view.selectionManager.isSelected(component)) {
					LOG.debug("Select single component at ${x.toInt()}/${y.toInt()}")
					editor.view.selectionManager.deselectAll()
					editor.view.selectionManager.select(scope)
				}
			}

			editor.dragManager.prepareDrag(component, x, y)

			target = editor.view.getInputEventHandler(e).mousePressed(mouseEventContext(e, x, y))
		} else {
			if (!e.isShiftDown) {
				editor.view.selectionManager.deselectAll()
			}
			if (allowRubberband) {
				LOG.trace("delegating to rubberband")
				target = rubberBandHandler
				target?.mousePressed(mouseEventContext(e, x, y))
			}
		}
	}

	override fun mouseDragged(e: MouseEvent, x: Double, y: Double) {
		tooltipHandler.clear(editor.view)
		if (!editor.view.editable) {
			return
		}

		if (!e.isLeftButtonDown) {
			LOG.trace("Drag with other than button 1: ${e.button.name}")
			return
		}
		if (dragCancelled) {
			return
		}

		if (LOG.isTraceEnabled()) {
			LOG.trace("drag to $x,$y, target is $target")
		}

		val context = mouseEventContext(e, x, y)
		if (target != null) {
			target = target?.mouseDragged(context)
			if (target != null) {
				return
			}
		}

		editor.dragManager.mouseDragged(context)
	}

	override fun mouseReleased(e: MouseEvent, x: Double, y: Double) {
		if (!editor.view.editable) {
			return
		}

		if (e.button != Button.BUTTON1) {
			return
		}

		LOG.trace("mouseReleased at $x,$y")

		editor.commandManager.active = commandManagerWasActive
		mouseDown = false
		if (dragCancelled) {
			dragCancelled = false
			target = null
			updateCursor(editor.drawing.getDrawableAt(x, y))
			return
		}

		val context = mouseEventContext(e, x, y)
		if (target != null) {
			target = target?.mouseReleased(context)
		}

		editor.dragManager.mouseReleased(context)

		if (target == null) {
			updateCursor(editor.drawing.getDrawableAt(x, y))
		}
	}

	/** ---- [SelectionToolImpl] */

	override fun dispose() {
		eventBus.unregister(PreferencesChangedEvent::class, preferencesChangedHandler)
		tooltipHandler.dispose()
	}
}
