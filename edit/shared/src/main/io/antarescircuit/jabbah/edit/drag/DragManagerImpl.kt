package io.antarescircuit.jabbah.edit.drag

import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.Modifier
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.draw.InputEventContext
import io.antarescircuit.jabbah.draw.InputEventHandler
import io.antarescircuit.jabbah.draw.InputEventHandlerAdapter
import io.antarescircuit.jabbah.draw.drawable.Movable
import io.antarescircuit.jabbah.edit.*
import io.antarescircuit.jabbah.edit.app.DrawingAppService
import io.antarescircuit.jabbah.edit.module.EditModule
import io.antarescircuit.jabbah.edit.snap.MultiComponentSnappable
import kotlin.math.abs
import kotlin.math.max

class DragManagerImpl(
	private val editor: Editor,
	private val drawingAppService: DrawingAppService = EditModule.drawingAppService,
	plugins: Collection<DragManagerPlugin> = emptySet(),
	private val moveRecorder: MoveRecorder? = null
) : InputEventHandlerAdapter<InputEventContext>(), DragManager {

	companion object {
		private val LOG by logger(DragManagerImpl::class)

		/** How many grid steps Shift + arrow key moves the selection. */
		const val LARGE_KEY_MOVE_STEPS = 10
	}

	private val plugins = mutableSetOf<DragManagerPlugin>()

	/** Ends the recording of [moveRecorder] for the current drag, once it moved something. */
	private var endRecording: (() -> Command?)? = null

	/**
	 * The components the current drag moves: the selection when it started moving. They stay the same if the selection
	 * changes meanwhile, so that the registered move is the one that happened.
	 */
	private var dragged: Collection<Component>? = null

	/** The components a drag moves, see [dragged]. */
	private val draggedSelection: Collection<Component> get() = dragged ?: editor.view.selectionManager.selection

	/**
	 * Set to `true` if any of the registered plugins implements [DragManagerDestinationPlugin], in which
	 * case destination [Component]s as drag targets are located.
	 */
	private var pluginsNeedDestination: Boolean = false

	/** The [Component] acting as reference for moving potentially many [Component]s. */
	private var movedReferenceComponent: Component? = null

	/** The location of [movedReferenceComponent] before moving it. */
	private var moveStartLocation = Point2D.ZERO

	/** The location of the mouse (model) at the start of dragging. */
	private var mouseStartLocation = Point2D.ZERO

	/** Stores the location of [movedReferenceComponent] before the last drag operation.*/
	private var moveLastLocation = Point2D.ZERO

	/** Support for snapping multiple [Component]s while being moved. Initialized when starting to drag.*/
	private var multiComponentSnappable: MultiComponentSnappable? = null

	/** The maximum drag distance reached during a single drag operation*/
	private var maxDragDistance: Int = 0

	init {
		plugins.forEach { registerPlugin(it) }
	}

	/** ---- [DragManager] interface */

	/** The [Component] currently being dragged for dropping into the [Drawing].*/
	override var dropComponent: Component? = null

	override fun registerPlugin(plugin: DragManagerPlugin) {
		plugins.add(plugin)
		pluginsNeedDestination = true
	}

	override fun prepareDrag(component: Component, x: Double, y: Double) {
		if (!component.isDragManager) {
			movedReferenceComponent = component
			moveStartLocation = Point2D(movedReferenceComponent!!.location)
			moveLastLocation = Point2D(x, y)
			mouseStartLocation = Point2D(x, y)
			maxDragDistance = 0
		}
	}

	override fun mouseDragged(context: InputEventContext): InputEventHandler<InputEventContext>? {
		if (dragged == null && movedReferenceComponent != null) dragged = editor.view.selectionManager.selection.toList()
		val selection = draggedSelection
		if (selection.size == 1 && selection.first().isDragManager) {
			return null
		}

		drag(
			selection,
			context.x,
			context.y,
			orthogonal = context.mouseEvent?.isShiftDown == true,
			doSnap = context.mouseEvent?.isAltDown != true
		)

		if (selection.size == 1) {
			involvePluginsDragged(selection.first())
		}

		editor.drawing.validate()
		return null
	}

	private fun drag(components: Collection<Component>, x: Double, y: Double, orthogonal: Boolean, doSnap: Boolean) {
		if (components.isEmpty() || movedReferenceComponent == null) {
			return
		}

		// Calculate the total mouse move vector (non-snapped), because switching from/to
		// orthogonal move must refer to the initial Component location
		var dx = x - mouseStartLocation.x
		var dy = y - mouseStartLocation.y

		if (orthogonal) {
			if (abs(dx) >= abs(dy)) {
				// move horizontally
				dy = 0.0
			} else {
				// move vertically
				dx = 0.0
			}
		}

		maxDragDistance = max(
			maxDragDistance,
			mouseStartLocation.distance(moveStartLocation.x + dx, moveStartLocation.y + dy).toInt()
		)

		// Calculate the delta move using the reference Component
		val delta = Point2D(moveStartLocation.x + dx, moveStartLocation.y + dy)
			.subtract(movedReferenceComponent!!.location)

		// Snap the new location
		var snap = Point2D.ZERO
		if (doSnap && editor.snapManager.snapEnabled) {
			if (components.size > 1) {
				if (multiComponentSnappable == null) {
					multiComponentSnappable = MultiComponentSnappable(components)
				}
				snap = editor.snapManager.snap(multiComponentSnappable!!, delta.x, delta.y)
			} else if (components.size == 1) {
				snap = editor.snapManager.snap(components.first(), delta.x, delta.y)
			}
		}

		if (endRecording == null && dropComponent == null) endRecording = moveRecorder?.begin(editor)
		// Move all selected [Components] by the same snapped offset
		Movable.moveBy(components, delta.x + snap.x, delta.y + snap.y)

		moveLastLocation = Point2D(x + snap.x, y + snap.y)
	}

	private fun involvePluginsDragged(component: Component) {
		var destination: Component? = null
		if (pluginsNeedDestination) {
			destination = editor.drawing.getDrawableAt(component.boundingBox) { it !== component }
		}
		plugins.forEach {
			if (it is DragManagerDestinationPlugin) {
				it.handleDragged(editor, component, destination)
			} else {
				it.handleDragged(editor, component)
			}
		}
	}

	override fun mouseReleased(context: InputEventContext): InputEventHandler<InputEventContext>? {
		if (movedReferenceComponent != null) {
			val selection = draggedSelection

			if (selection.size == 1 && selection.first().isDragManager) {
				return null
			}

			val additionalCommands = if (selection.size == 1 && maxDragDistance > 0) {
				involvePluginsDragFinished(selection.first())
			} else {
				emptyList()
			}

			if (additionalCommands.isNotEmpty() || moveStartLocation != movedReferenceComponent?.location) {
				try {
					val offset = movedReferenceComponent!!.location.subtract(moveStartLocation)
					logMove("mouse", offset, additionalCommands.size)
					drawingAppService.move(
						selection,
						offset,
						editor,
						register = true,
						additionalCommands = additionalCommands,
						result = endRecording
					)
				} catch (e: Throwable) {
					LOG.error("mouseReleased: error '${e.message}'")
					throw e
				}
			}
		}

		involvePluginsDragTerminated()
		return null
	}

	override fun keyPressed(context: InputEventContext): InputEventHandler<InputEventContext>? {
		if (context.keyEvent?.key == KeyEvent.VK_ALT) {
			return this
		}
		if (movedReferenceComponent != null && context.keyEvent?.key == KeyEvent.VK_SHIFT) {
			val selection = draggedSelection
			if (selection.size == 1 && selection.first().isDragManager) {
				return null
			}
			drag(selection, moveLastLocation.x, moveLastLocation.y, orthogonal = true, doSnap = true)
		}
		return null
	}

	override fun keyReleased(context: InputEventContext): InputEventHandler<InputEventContext>? {
		if (movedReferenceComponent != null &&  context.keyEvent?.key == KeyEvent.VK_SHIFT) {
			val selection = draggedSelection
			if (selection.size == 1 && selection.first().isDragManager) {
				return null
			}
			drag(selection, moveLastLocation.x, moveLastLocation.y, orthogonal = false, doSnap = true)
		}
		return null
	}

	private fun involvePluginsDragFinished(component: Component): List<Command> {
		val commands = mutableListOf<Command>()
		plugins.forEach { commands.addAll(it.handleDragFinished(editor, component)) }
		return commands
	}

	private fun involvePluginsDragTerminated() {
		endRecording = null
		dragged = null
		multiComponentSnappable = null
		movedReferenceComponent = null
		dropComponent = null
		plugins.forEach { it.handleDragTerminated(editor) }
	}

	override fun isMoveKey(event: KeyEvent): Boolean =
		when(event.key) {
			KeyEvent.VK_RIGHT, KeyEvent.VK_LEFT, KeyEvent.VK_UP, KeyEvent.VK_DOWN ->
				event.modifiers == 0 || event.modifiers == Modifier.Alt.mask || event.modifiers == Modifier.Shift.mask
			else -> false
		}

	/** Arrow keys move by a grid step, with Alt by one unit and with Shift by [LARGE_KEY_MOVE_STEPS] grid steps. */
	override fun moveByKeyEvent(event: KeyEvent) {
		val direction = getKeyMoveDirection(event).toPoint2D()
		val offset = when {
			event.isAltDown -> direction
			event.isShiftDown -> direction.multiply(editor.view.grid.distance * LARGE_KEY_MOVE_STEPS)
			else -> direction.multiply(editor.view.grid.distance)
		}
		logMove("key", offset, 0)
		drawingAppService.move(
			movables = editor.view.selectionManager.selection,
			offset = offset,
			editor,
			register = false
		)
	}

	override fun cancelDrag() {
		val reference = movedReferenceComponent ?: return
		val selection = draggedSelection
		if (!(selection.size == 1 && selection.first().isDragManager)) {
			Movable.moveBy(selection, moveStartLocation.subtract(reference.location))
		}
		involvePluginsDragTerminated()
		editor.drawing.validate()
	}

	override fun setDropComponent(component: Component?, location: Point2D?) {
		if (component != null) {
			if (dropComponent != null) {
				drag(listOf(component), location!!.x, location.y, orthogonal = false, doSnap = true)
				involvePluginsDragged(component)
			} else {
				component.location = location!!
				prepareDrag(component, location.x, location.y)
				dropComponent = component
				editor.view.animationContainer.add(component)
			}
			dropComponent!!.validate()
		} else {
			if (dropComponent != null) {
				editor.view.animationContainer.remove(dropComponent!!)
				editor.drawing.validate()
			}
			involvePluginsDragTerminated()
		}
	}

	override fun finishDrop(component: Component): Collection<Command> =
		involvePluginsDragFinished(component)

	/** ---- [DragManagerImpl] */

	private fun logMove(action: String, offset: Point2D, additionalCommandsCount: Int) {
		val selection = draggedSelection
		if (selection.size == 1) {
			LOG.userTrail("Move component '${selection.first().type}' with ID ${selection.first().id} with $action by $offset, $additionalCommandsCount additional commands")
		} else {
			LOG.userTrail("Move ${selection.size} components by $action")
		}
	}

	private fun getKeyMoveDirection(event: KeyEvent): Direction {
		return when(event.key) {
			KeyEvent.VK_RIGHT -> Direction.EAST
			KeyEvent.VK_LEFT -> Direction.WEST
			KeyEvent.VK_UP -> Direction.NORTH
			KeyEvent.VK_DOWN -> Direction.SOUTH
			else -> throw IllegalArgumentException("KeyEvent doesn't represent a move direction")
		}
	}
}