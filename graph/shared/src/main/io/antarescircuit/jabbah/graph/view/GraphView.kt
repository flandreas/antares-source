package io.antarescircuit.jabbah.graph.view

import io.antarescircuit.jabbah.base.Issue
import io.antarescircuit.jabbah.base.collection.ImmutableList
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.Snapper
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.view.net.node.NodeView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView

interface GraphViewFactory {
	fun create(name: TranslatableText?): GraphView
	fun create(model: Graph): GraphView
}

/**
 * A [Drawing] that consists of [GraphElementView]s.
 *
 * When [GraphElementView]s are added to or removed from a [GraphView], the underlying [Graph] is
 * automatically updated with the [GraphElement] of the added or removed [GraphElementView].
 *
 * Disposing a [GraphView] detaches it and all contained [GraphElementView]s from their models,
 * and releases held resources.
 */
interface GraphView : Drawing<GraphElementView<*>> {

	/** The [Graph] that this [GraphView] displays. Only `null` during deserialization.*/
	var graph: Graph?

	/**
	 * Holds the [Snapper] to be used by all automatic layout activity being done on [GraphElementView]s
	 * displayed by this [GraphView].
	 */
	var snapper: Snapper?

	/** Returns the [Scenarios] that are defined for this [GraphView].*/
	val scenarios: Scenarios

	/** Returns the [Usecases] that are defined for this [GraphView].*/
	val usecases: Usecases

	/** The current [Scenario] of this [GraphView], if any. Posts a [ScenarioEvent] if changed.*/
	var currentScenario: Scenario?

	/** The current [ScenarioStep] of this [GraphView], if any. Posts a [ScenarioStepEvent] if changed.*/
	var currentScenarioStep: ScenarioStep?

	/** The number of [NetViews][NetView] of this [GraphView]. Mainly for testing. */
	val netViewsCount: Int

	/**
	 * Determines whether the UI allows the user to connect multiple [OutputPorts][OutputPort]
	 * to the same [Net], which can lead to signal conflicts during simulation.
	 */
	val allowMultipleOutputsPerNet: Boolean

	fun getWithModelId(modelId: Int): GraphElementView<*>?

	/**
	 * Asks this [GraphView] to make sure that all its [GraphElementView]s are properly bound to their models.
	 *
	 * This method is automatically called typically before simulation is started and is needed because [GraphView]s
	 * can contain [SubGraphVerticeView]s that might depend on model information of the referenced sub
	 * [Graph], which is not available before [Graph] binding. Note however that this method should **not** bind
	 * [Graph] models in terms of [Graph.bind]; this is the responsibility of other classes.
	 */
	fun bind(deep: Boolean)

	/**
	 * Called when execution on this [GraphView] has been started, or when this [GraphView] is opened
	 * while the execution has already been running.
	 */
	fun executionStart(signalHandler: SignalHandler)

	fun executionStartDone(signalHandler: SignalHandler)

	/**
	 * Called when execution on this [GraphView] has been stopped.
	 */
	fun executionStop(signalHandler: SignalHandler)

    /** Collects integrity issues from direct children only, without descending into subgraphs. */
    fun checkIntegrity(): Set<Issue> = drawables.flatMapTo(linkedSetOf()) { it.checkIntegrity() }

	/**
	 * Checks for design errors in the [Graph] and posts an [Issue] on this [GraphView]'s [EventBus] for every
	 * detected error. This is called before execution of this [GraphView] is started. Design errors are defined
	 * in terms of [GraphElement.designError].
	 * @return `true` if the design is okay, `false` if a design error has been found
	 */
	fun checkDesign(signalHandler: SignalHandler, eventBus: EventBus): Boolean = graph?.checkDesign(signalHandler, eventBus) ?: true

	/**
	 * Creates a clone of this [GraphView] that is connected with another model instance, and **not**
	 * with the [Graph] of this [GraphView].
	 *
	 * @param model the [Graph] with which the created clone is connected. Must have the same structure like this
	 *      [GraphView]'s model.
	 * @return a clone of this [GraphView] that is connected with [model]
	 */
	fun cloneForExistingModel(model: Graph): GraphView

	fun getVerticeView(name: String): VerticeView<*>?

	fun getVerticeViews(): ImmutableList<VerticeView<*>>

	/** Returns all [EdgeView]s that this [GraphView] contains.*/
	fun getEdgeViews(): ImmutableList<EdgeView<*>>

	/** Returns the [EdgeView] that is connected with the specified [Port], if any.*/
	fun getEdgeView(port: Port<*>, ignoredEdgeView: EdgeView<*>? = null): EdgeView<*>?

	fun getNodeViews(): ImmutableList<NodeView<*>>

	/** Returns all [GraphPortView]s that this [GraphView] contains.*/
	fun getGraphPortViews(): ImmutableList<GraphPortView<*>>

	/** Returns the [GraphPortView] of the [GraphPort] with the specified name, if any.*/
	fun getGraphPortView(portName: String): GraphPortView<*>?

	fun getControlViewSources(): ImmutableList<ControlViewSource<Vertice>>

	/** Returns the [ControlViewSource] with the specified ID, if any.*/
	fun getControlViewSource(controlId: String): ControlViewSource<Vertice>?

	/** Returns all [GraphElementView]s of a particular [GraphElement].*/
	fun getElementViews(element: GraphElement): ImmutableList<GraphElementView<*>>

	/** Returns all [SubGraphVerticeView] that this [GraphView] contains.*/
	fun getSubGraphVerticeViews(): ImmutableList<SubGraphVerticeView<*>>

	/**
	 * Removes the specified [NetView] from this [GraphView].
	 * This should only be used if [NetViews][NetView] are joined as a result of complex operations.
	 * In normal operations, [NetViews][NetView] are removed as the result of removing [NetViewElement], and
	 * that is covered internally by implementations of [GraphView].
	 */
	fun removeNetView(netView: NetView<*>)

	/**
	 * Informs this [GraphView] whether it is detached or not, where "detached" means that it is simulated
	 * as a non-root [GraphView], that the non-deep simulation uses its execution script, and that its content
	 * might not show accurate signals. Implementations can react accordingly on the UI, e.g. NOT running
	 * any unnecessary signal flow animations.
	 */
	fun handleDetached(detached: Boolean)

}