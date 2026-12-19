package io.antarescircuit.antares.web

import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.antares.view.analog.CurrentFlowAnimationSpeed
import io.antarescircuit.jabbah.base.Action
import io.antarescircuit.jabbah.base.JsExportable
import io.antarescircuit.jabbah.base.Status
import io.antarescircuit.jabbah.base.StatusType
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.execution.module.ExecutionModule
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import io.antarescircuit.jabbah.graph.model.net.SignalConflictBehaviour
import io.antarescircuit.jabbah.edit.DrawingView
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.GraphViewAnimationType
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.graph.view.net.node.NodeView
import io.antarescircuit.jabbah.graph.view.scenario.CurrentScenarioMode
import io.antarescircuit.jabbah.graph.view.scenario.ScenarioMode
import io.antarescircuit.antares.view.input.KeyboardView
import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.KeyEventImpl
import io.antarescircuit.jabbah.base.event.KeyEventType
import io.antarescircuit.jabbah.draw.Drawable
import io.antarescircuit.jabbah.draw.Focusable
import io.antarescircuit.jabbah.draw.FocusManager
import io.antarescircuit.jabbah.draw.view.FocusDrawablePlayer
import io.antarescircuit.jabbah.execution.actor.ActorInteractionContext
import io.antarescircuit.jabbah.execution.actor.ActorView
import io.antarescircuit.jabbah.graph.view.ControlView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.vertice.AbstractSubGraphVerticeView
import io.antarescircuit.jabbah.graph.view.vertice.ControlViewVisibility

/**
 * Simulation options and view toggles of the desktop's "Simulation" and "View" menus
 * (`GraphMenuBarBuilder`, `AntaresMenuBarBuilder`): deep simulation, pause on issue,
 * soft breakpoints, simulation time, interactive propagation delay, animation, noise, signal conflicts,
 * scenario texts, oscilloscope, plus the analog current flow speed and component IDs.
 */
@JsExportable
class WebSimulation internal constructor(private val ctx: WebEditorContext) {

	/** A checkable option: its state, whether it can be changed now, and how to toggle it. */
	private class Option(val checked: () -> Boolean, val enabled: () -> Boolean, val toggle: () -> Unit)

	private val panel get() = ctx.frame().graphPanelViewController
	private val contextHolder get() = ctx.frame().applicationContextHolder
	private val scheduler get() = contextHolder.scheduler
	private val animation get() = GraphViewModule.currentGraphViewAnimationType

	/** The circuit's view, if it shows a [GraphView] (the oscilloscope is part of the circuit's drawing). */
	@Suppress("UNCHECKED_CAST")
	private val graphDrawingView: DrawingView<GraphElementView<*>, GraphView>?
		get() = ctx.editor.view.takeIf { it.drawing is GraphView } as? DrawingView<GraphElementView<*>, GraphView>

	/** Shows or hides the oscilloscope, like the desktop's `OscilloscopeVisibilityAction`. */
	private val oscilloscope = Option(
		{ graphDrawingView?.let { oscilloscopes.isOscilloscopeDisplayed(it.drawing) } ?: false },
		{ graphDrawingView?.editable == true && !scheduler.isActive },
	) {
		graphDrawingView?.let { view ->
			if (oscilloscopes.isOscilloscopeDisplayed(view.drawing)) oscilloscopes.hideOscilloscope(view)
			else oscilloscopes.displayOscilloscope(view)
		}
	}

	private val oscilloscopes get() = GraphViewModule.oscilloscopeViewService

	private val noiseGenerators get() = listOf(ExecutionModule.noNoiseGenerator, ExecutionModule.randomNoiseGenerator)

	/** Like a Swing check box menu item: toggles [Action.selected] first, then executes the action. */
	private fun actionOption(action: () -> Action) = Option({ action().selected }, { action().enabled }) {
		val a = action()
		a.selected = !a.selected
		a.execute(ActionEvent(null, this, 0, "toggle", System.currentTimeMillis()))
	}

	private val options: Map<String, Option> by lazy {
		mapOf(
			"deepSimulation" to actionOption { panel.executionDepthAction },
			"pauseOnIssue" to actionOption { panel.stopOnIssueAction },
			"softBreakpoints" to actionOption { panel.enableSoftBreakpointsAction },
			"simulationTime" to actionOption { panel.simulationTimeStatusEnabledAction },
			"interactiveDelay" to actionOption { panel.enableInteractivePropagationDelayAction },
			"oscilloscope" to oscilloscope,
			"animation" to Option({ animation.graphViewAnimationType == GraphViewAnimationType.Animation }, { true }) {
				val on = animation.graphViewAnimationType == GraphViewAnimationType.Animation
				animation.graphViewAnimationType = if (on) GraphViewAnimationType.None else GraphViewAnimationType.Animation
			},
			"scenarioBreakpoints" to Option({ contextHolder.scenarioBreakpoints.enabled }, { true }) {
				contextHolder.scenarioBreakpoints.enabled = !contextHolder.scenarioBreakpoints.enabled
			},
		)
	}

	/**
	 * Returns all options as JSON: `options` (name → `{checked, enabled}`), the selected `noise`, `conflict` and
	 * `scenarioMode` with their choices, the analog `currentFlow` speed, the simulation `time` shown in the
	 * desktop's status bar (or `null`), whether the execution time can be reset and the selected component IDs.
	 */
	fun state(): String = ctx.guarded("null") {
		val optionsJs = jObj {
			options.forEach { (name, option) ->
				val checked = option.checked()
				val enabled = option.enabled()
				name to jObj {
					"checked" to checked
					"enabled" to enabled
				}
			}
		}
		val noise = ExecutionModule.noiseGeneratorHolder.current.nameKey
		val noiseChoices = noiseGenerators.map { choice(it.nameKey, Translations.getString("${it.nameKey}.name")) }
		val conflict = GraphModelModule.signalConflictBehaviourHolder.current.customName
		val conflictChoices = SignalConflictBehaviour.entries.map { choice(it.customName, it.toString()) }
		val scenarioMode = CurrentScenarioMode.mode.customName
		val scenarioModes = ScenarioMode.entries.map { choice(it.customName, it.toString()) }
		val analog = (ctx.editor.drawing as? GraphView)?.graph?.type == AntaresGraphTypes.Analog
		val speed = CurrentFlowAnimationSpeed.speed
		val turbo = CurrentFlowAnimationSpeed.turbo
		val minSpeed = CurrentFlowAnimationSpeed.MIN_SPEED
		val maxSpeed = CurrentFlowAnimationSpeed.MAX_SPEED
		// Computed here instead of the desktop's status text, which isn't updated at the highest speeds
		val executing = ctx.frame().applicationModeHolder.currentMode.isExecute()
		// The next simulation starts at 0 again
		if (!executing) timeOrigin = 0
		val time = if (executing) shownTime() else null
		val canResetTime = scheduler.isActive
		val ids = selectedIds()
		val parts = if (executing) parts() else emptyList()
		val focused = parts.indexOfFirst { it.part.isFocusOwner }
		val focusedLabel = parts.getOrNull(focused)?.let(::label)
		toJson(jObj {
			"options" to optionsJs
			"noise" to noise
			"noiseChoices" to jArr(noiseChoices)
			"conflict" to conflict
			"conflictChoices" to jArr(conflictChoices)
			"scenarioMode" to scenarioMode
			"scenarioModes" to jArr(scenarioModes)
			"analog" to analog
			"currentFlow" to jObj {
				"speed" to speed
				"turbo" to turbo
				"min" to minSpeed
				"max" to maxSpeed
			}
			"time" to time
			"canResetTime" to canResetTime
			"selectedIds" to ids
			"parts" to jObj {
				"count" to parts.size
				"focused" to focused
				"label" to focusedLabel
			}
		})
	}

	private fun choice(id: String, label: String) = jObj {
		"id" to id
		"label" to label
	}

	/** Toggles option [name], see [state]. */
	fun toggle(name: String) = ctx.guarded(Unit) {
		val option = options[name] ?: return@guarded
		if (option.enabled()) option.toggle()
		ctx.notifyChanged()
	}

	/** Selects the noise generator [id] (its name key). */
	fun setNoise(id: String) = ctx.guarded(Unit) {
		noiseGenerators.firstOrNull { it.nameKey == id }?.let { ExecutionModule.noiseGeneratorHolder.current = it }
		ctx.notifyChanged()
	}

	/** Sets how signal conflicts are reported, like the desktop's `SignalConflictBehaviourAction`. */
	fun setConflictBehaviour(id: String) = ctx.guarded(Unit) {
		val behaviour = SignalConflictBehaviour.withName(id)
		BaseModule.properties.customize(SignalConflictBehaviour.PROP_SIGNAL_CONFLICT_BEHAVIOUR, behaviour.customName)
		GraphModelModule.signalConflictBehaviourHolder.current = behaviour
		ctx.notifyChanged()
	}

	/** Sets when scenario texts are shown during simulation. */
	fun setScenarioMode(id: String) = ctx.guarded(Unit) {
		CurrentScenarioMode.mode = ScenarioMode.withName(id)
		ctx.notifyChanged()
	}

	/** Sets the speed of the current flow animation in analog circuits. */
	fun setCurrentFlow(speed: Int, turbo: Boolean) = ctx.guarded(Unit) {
		CurrentFlowAnimationSpeed.speed = speed.coerceIn(CurrentFlowAnimationSpeed.MIN_SPEED, CurrentFlowAnimationSpeed.MAX_SPEED)
		CurrentFlowAnimationSpeed.turbo = turbo
		ctx.notifyChanged()
	}

	/**
	 * Resets the shown simulation time to 0, like the desktop's `ResetExecutionTimeAction`. Only the shown time is
	 * rebased: the scheduler's own time stays, since pending events (e.g. of a clock) and its real-time pacing rely on
	 * it. Returns an error message if that isn't possible, otherwise an empty string.
	 */
	fun resetExecutionTime(): String = ctx.guarded("") {
		if (!scheduler.isActive) return@guarded ""
		timeOrigin = scheduler.executionTime
		ctx.notifyChanged()
		""
	}

	/** The scheduler time shown as 0 since [resetExecutionTime]. */
	private var timeOrigin = 0L

	private fun shownTime(): String {
		val now = scheduler.executionTime
		return "${io.antarescircuit.jabbah.base.StringUtils.formatLong(now - timeOrigin)} ns"
	}

	/** ---- Operating parts with the keyboard while simulating */

	/** An interactive [part] and the component of the shown circuit that shows it (itself, or its sub-circuit). */
	private class Part(val part: Focusable, val shownIn: Drawable)

	private var parts: List<Part> = emptyList()

	/** The drawing [parts] were collected from: the circuit can't change while simulating, only the shown one. */
	private var partsDrawing: Any? = null

	/**
	 * The interactive parts of the shown circuit (switches, buttons, keyboards, circuit inputs, …, also on the
	 * control panels of sub-circuits) in reading order, which Tab goes through while simulating.
	 */
	private fun parts(): List<Part> {
		val drawing = ctx.editor.view.drawing
		if (drawing !== partsDrawing) {
			partsDrawing = drawing
			val byPosition = compareBy<Drawable>({ it.boundingBox.minY }, { it.boundingBox.minX })
			parts = (drawing as? GraphView)?.getVerticeViews().orEmpty().sortedWith(byPosition).flatMap { view ->
				val controls = (view as? AbstractSubGraphVerticeView)
					?.takeIf { it.controlViewVisibility != ControlViewVisibility.Never }
					?.getControlViewComponents().orEmpty()
					.sortedWith(byPosition)
					.map { it.controlView }
				(listOf(view) + controls).filter { it is Focusable && it.isFocusable }.map { Part(it as Focusable, view) }
			}
		}
		return parts
	}

	private fun label(part: Part): String = when (val p = part.part) {
		is ControlView<*> -> p.controlName
		is VerticeView<*> -> listOfNotNull(p.model.type, p.model.name).distinct().joinToString(" ")
		else -> ""
	}

	/**
	 * Gives the focus to the interactive part with [index] (see [parts]) and brings it into view, or takes it away
	 * with -1. The focused part takes the keys, e.g. Enter, 0 and 1 for switches, digits and arrows for inputs.
	 */
	fun focusPart(index: Int) = ctx.guarded(Unit) {
		if (!ctx.frame().applicationModeHolder.currentMode.isExecute()) return@guarded
		val part = parts().getOrNull(index)
		if (part == null) {
			FocusManager.resetFocus()
		} else {
			part.part.requestFocus()
			FocusDrawablePlayer.ensureVisible(listOf(part.shownIn), ctx.editor.view)
		}
		ctx.notifyChanged()
	}

	/** The part that [operatePart] pressed, which its release lets go of, also when the focus moved on meanwhile. */
	private var pressedPart: ActorView? = null

	/**
	 * Presses ([down]) or releases the focused part like Enter does, for Space (which the page doesn't hand on to the
	 * circuit while a part has the focus). A keyboard gets the Space itself.
	 */
	fun operatePart(down: Boolean) = ctx.guarded(Unit) {
		val focused = FocusManager.focusOwner as? ActorView
		val owner = (if (down) focused else pressedPart ?: focused) ?: return@guarded
		pressedPart = if (down) owner else null
		if (!ctx.frame().applicationModeHolder.currentMode.isExecute()) return@guarded
		val type = if (down) KeyEventType.PRESSED else KeyEventType.RELEASED
		val event = if (owner is KeyboardView) KeyEventImpl(type, key = KeyEvent.VK_SPACE, keyChar = ' ')
			else KeyEventImpl(type, key = KeyEvent.VK_ENTER, keyChar = '\n')
		val context = ActorInteractionContext(scheduler, ctx.editor.view, keyEvent = event)
		val handler = owner.getActorInteractionHandler(context)
		if (down) handler.keyPressed(context) else handler.keyReleased(context)
	}

	/** The IDs of the selected components as shown by the desktop's `DisplayIdsAction` (without nodes). */
	private fun selectedIds(): String =
		ctx.editor.view.selectionManager.selection
			.filter { it !is NodeView<*> }
			.map { (it as Component).id }
			.sorted()
			.joinToString(",")
}
