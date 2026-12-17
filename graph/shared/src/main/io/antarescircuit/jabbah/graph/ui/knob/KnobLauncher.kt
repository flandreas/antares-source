package io.antarescircuit.jabbah.graph.ui.knob

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.event.*
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.time.Timer
import io.antarescircuit.jabbah.draw.*
import io.antarescircuit.jabbah.draw.graphics.Cursor
import io.antarescircuit.jabbah.draw.view.TooltipManager
import io.antarescircuit.jabbah.edit.DrawingView
import io.antarescircuit.jabbah.edit.properties.magnitude.MagnitudeValue
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.ActorInteractionContext
import io.antarescircuit.jabbah.execution.actor.ActorInteractionHandler
import io.antarescircuit.jabbah.execution.scheduler.Scheduler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerActivationStateEvent

interface KnobLauncher {
	/**
	 * Launches a new [KnobView] after the mouse pointer has stayed within the client component for the
	 * configured delay time.
	 *
	 * @param initialValue the initial value to be displayed by the [KnobView]
	 * @param location the location in global model space where the center of the [KnobView] should be located
	 * @param mouseMovedCondition the condition that must be `true` during the entire delay time. This is
	 * typically implemented as [Drawable.contains] regarding the client that requests the [KnobView].
	 * @param displayHandler the additional code to be executed when the [KnobView] is displayed.
	 * Allows the client to reset any of its state, e.g. hover highlighting over a button that initiates launching
	 * @param valueChangeHandler called by this [KnobLauncherImpl] whenever the [KnobView]'s value has changed
	 * @param signalHandler the [SignalHandler] in whose context the [KnobView] is launched. If set, [KnobLauncher]
	 * listens for deactivations of the [Scheduler], which result in hiding the [KnobView]
	 */
	fun launchAfterDelay(
		initialValue: MagnitudeValue,
		location: Point2D,
		mouseMovedCondition: (ActorInteractionContext) -> Boolean,
		displayHandler: () -> Unit = {},
		valueChangeHandler: (MagnitudeValue) -> Unit,
		signalHandler: SignalHandler? = null
	): ActorInteractionHandler

	fun launchImmediately(
		view: DrawingView<*,*>,
		initialValue: MagnitudeValue,
		location: Point2D,
		mouseMovedCondition: (ActorInteractionContext) -> Boolean,
		displayHandler: () -> Unit = {},
		valueChangeHandler: (MagnitudeValue) -> Unit,
		signalHandler: SignalHandler? = null
	): ActorInteractionHandler

	fun hide()
}

/**
 * Utility class for launching a [KnobView] for a client component after the mouse pointer has stayed
 * within the client component during a particular delay time, similar to tooltip delays.
 */
object KnobLauncherImpl : KnobLauncher {

	private val LOG by logger(KnobLauncherImpl::class)

	/** The factor of [TooltipManager.PROP_DELAY] for delaying displaying the [KnobView].*/
	private const val DELAY_FACTOR = 0.7

	private val timerDelay: Int get() = (DELAY_FACTOR * BaseModule.properties.getInt(TooltipManager.PROP_DELAY)).toInt()
	private val handler = Handler()
	private var timer: Timer? = null
	private val knobView: KnobView by lazy { KnobView() }

	private var drawingView: DrawingView<*,*>? = null
	private lateinit var initialValue: MagnitudeValue
	private var location: Point2D = Point2D.ZERO
	private var mouseMovedCondition: ((ActorInteractionContext) -> Boolean)? = null
	private var displayHandler: (() -> Unit)? = null
	private var valueChangeHandler: ((MagnitudeValue) -> Unit)? = null
	private var signalHandler: SignalHandler? = null
	private var oldStatus: String? = null
	/** Whether a dial that would stick out of the visible area is moved into it (see [keepVisible]); off on the desktop. */
	var keepInView = false
	/** Whether the pointer has been inside the shown dial; it may start outside if the dial was moved into view. */
	private var enteredDial = true
	/** View pixels the pointer may stray from its path towards a dial it hasn't entered yet. */
	private const val POINTER_SLACK = 8.0

	private val activationStateHandler: EventHandler<SchedulerActivationStateEvent> = {
		if (it.scheduler === signalHandler && !it.scheduler.isActive && drawingView	!= null) {
			hide()
		}
	}

	override fun launchAfterDelay(
		initialValue: MagnitudeValue,
		location: Point2D,
		mouseMovedCondition: (ActorInteractionContext) -> Boolean,
		displayHandler: () -> Unit,
		valueChangeHandler: (MagnitudeValue) -> Unit,
		signalHandler: SignalHandler?
	): ActorInteractionHandler {
		this.initialValue = initialValue
		this.location = location
		this.mouseMovedCondition = mouseMovedCondition
		this.displayHandler = displayHandler
		this.valueChangeHandler = valueChangeHandler
		this.signalHandler = signalHandler

		return handler
	}

	override fun launchImmediately(
		view: DrawingView<*,*>,
		initialValue: MagnitudeValue,
		location: Point2D,
		mouseMovedCondition: (ActorInteractionContext) -> Boolean,
		displayHandler: () -> Unit,
		valueChangeHandler: (MagnitudeValue) -> Unit,
		signalHandler: SignalHandler?
	): ActorInteractionHandler {
		this.initialValue = initialValue
		this.location = location
		this.mouseMovedCondition = mouseMovedCondition
		this.displayHandler = displayHandler
		this.valueChangeHandler = valueChangeHandler
		this.signalHandler = signalHandler

		display(view)

		return handler
	}

	private fun startTimerIfNeeded(view: DrawingView<*,*>) {
		if (timer == null) {
			LOG.trace("starting KnobView timer")
			drawingView = view
			timer = System.createTimer()
			timer!!.initialize(timerDelay) { display(view) }
			timer!!.start()
		}
	}

	private fun stopTimer() {
		timer?.let {
			it.stop()
			timer = null
		}
	}

	private fun display(view: DrawingView<*,*>) {
		stopTimer()

		knobView.valueChangeHandler = { valueChangeHandler!!.invoke(it) }
		knobView.location = location
		knobView.value = initialValue
		knobView.defaultValue = initialValue

		signalHandler?.eventBus?.register(SchedulerActivationStateEvent::class, activationStateHandler)
		drawingView = view

		LOG.trace("show KnobView")
		knobView.zoomPan = view.zoomPan
		enteredDial = true
		if (keepInView) keepVisible(view)
		knobView.dismissed = false
		view.content.ghostContainer.add(knobView)
		view.content.ghostContainer.validate()
		view.setCursor(Cursor.CLICK)

		oldStatus = Status.replace(StatusType.Tool, Translations.getString("graph.knob.toolStatus"))

		displayHandler?.invoke()
	}

	/**
	 * Moves the dial into the part of the view not covered by overlays (see [io.antarescircuit.jabbah.draw.view.ViewSpace.area])
	 * if it would stick out of it, e.g. for a component at the canvas edge. A dial larger than that area is centered in it.
	 */
	private fun keepVisible(view: DrawingView<*,*>) {
		val area = view.space.area
		val topLeft = view.viewToModel(Point2D(area.minX, area.minY))
		val bottomRight = view.viewToModel(Point2D(area.maxX, area.maxY))
		val box = knobView.boundingBox
		fun shift(min: Double, max: Double, visibleMin: Double, visibleMax: Double) = when {
			max - min > visibleMax - visibleMin -> (visibleMin + visibleMax) / 2 - (min + max) / 2
			min < visibleMin -> visibleMin - min
			max > visibleMax -> visibleMax - max
			else -> 0.0
		}
		val dx = shift(box.minX, box.maxX, topLeft.x, bottomRight.x)
		val dy = shift(box.minY, box.maxY, topLeft.y, bottomRight.y)
		if (dx != 0.0 || dy != 0.0) knobView.location = Point2D(location.x + dx, location.y + dy)
		enteredDial = knobView.contains(location.x, location.y)
	}

	override fun hide() {
		knobView.dismissed = true
		drawingView?.apply {
			content.ghostContainer.remove(knobView)
			content.ghostContainer.validate()
		}
		signalHandler?.eventBus?.unregister(activationStateHandler)

		Status.set(StatusType.Tool, oldStatus)
	}

	/**
	 * Closes the dial if it is shown and the model point ([x], [y]) is outside it, e.g. for a press elsewhere. With a
	 * mouse the dial closes when the pointer leaves it; a tap on a touch screen doesn't move a pointer away.
	 */
	fun hideIfOutside(x: Double, y: Double, pointerMoved: Boolean = false) {
		val view = drawingView ?: return
		if (!view.content.ghostContainer.contains(knobView)) return
		if (knobView.contains(x, y)) {
			enteredDial = true
			return
		}
		// A dial moved away from its launch point (see keepVisible) stays open while the pointer heads towards it
		if (pointerMoved && !enteredDial) {
			val center = knobView.boundingBox.center
			val slack = POINTER_SLACK / knobView.zoomPan!!.zoomFactor * knobView.zoomPan!!.devicePixelRatio()
			if (center.distance(x, y) <= center.distance(location) + slack) return
		}
		hide()
	}

	/** Cancels a pending launch and closes the dial, e.g. when the pointer leaves the view or on Escape. */
	fun cancel() {
		stopTimer()
		if (drawingView?.content?.ghostContainer?.contains(knobView) == true) hide()
	}

	private class Handler : InputEventHandlerAdapter<ActorInteractionContext>() {
		override fun mouseMoved(context: ActorInteractionContext): InputEventHandler<ActorInteractionContext>? {
			val view = context.view as DrawingView<*,*>

			if (view.content.ghostContainer.contains(knobView)) {
				return null
			}

			if (mouseMovedCondition!!.invoke(context)) {
				startTimerIfNeeded(view)
				return this
			}

			stopTimer()
			return null
		}
	}
}


