package io.antarescircuit.jabbah.graph.view.graph

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.collection.ImmutableList
import io.antarescircuit.jabbah.base.collection.toImmutableList
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.help.HelpId
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.Drawable
import io.antarescircuit.jabbah.draw.DrawableContainer
import io.antarescircuit.jabbah.draw.InputEventContext
import io.antarescircuit.jabbah.draw.container.DrawableBagInputEventHandler
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.Snapper
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.model.rectangle.RectangleComponent
import io.antarescircuit.jabbah.edit.model.DrawingImpl
import io.antarescircuit.jabbah.edit.model.text.ScriptProperty
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.edit.model.text.description.Name
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.ActorView
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.graph.GraphGlobalIdentityProvider
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import io.antarescircuit.jabbah.graph.view.*
import io.antarescircuit.jabbah.graph.view.net.netview.NetViewImpl
import io.antarescircuit.jabbah.graph.view.net.netview.NetViewPartitioner
import io.antarescircuit.jabbah.graph.view.net.node.NodeView
import io.antarescircuit.jabbah.graph.view.scenario.ScenariosImpl
import io.antarescircuit.jabbah.graph.view.usecase.UsecasesImpl
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import io.antarescircuit.jabbah.io.*

/**
 * A standard implementation of the [GraphView] interface.
 */
open class GraphViewImpl(
	override var graph: Graph?,
	protected val eventBus: EventBus = BaseModule.eventBus,
) : DrawingImpl<GraphElementView<*>>(), GraphView, Bean {

	constructor() : this(TranslatableText(Translations.getString("graph.name.unknown")))
	constructor(name: TranslatableText, type: GraphType = GraphModelModule.graphTypeRegistry.default) : this(GraphModelModule.graphFactory.create(name, type))

	companion object {
		private val LOG by logger(GraphViewImpl::class)

		val SCRIPT_HELP_ID = HelpId("graph.GraphView.script")

		/** Use the same single [GraphViewInputEventHandler] instance for all [GraphViewImpl]. */
		var inputEventHandler: GraphViewInputEventHandler<GraphElementView<*>>? = null
	}

	/** Manages the [NetView]s for all [Net]s of the [Graph].*/
	private val netViewMap: MutableMap<Net<Any>, NetView<Any>> = mutableMapOf()

	private var cachedDrawingOrder: List<GraphElementView<*>>? = null

	/** [getVerticeViews] and [getEdgeViews], which are frequently used, e.g. by every wire layout. */
	private var cachedVerticeViews: ImmutableList<VerticeView<*>>? = null
	private var cachedEdgeViews: ImmutableList<EdgeView<*>>? = null

	/** ---- [Any] */

	override fun toString(): String {
		return graph?.name?.value ?: ""
	}

	/** ---- UI properties */

	override var name: Name
		get() = graph!!.name
		set(value) {
			graph!!.name = value
		}

	val type: GraphType? get() = graph?.type

	@Suppress("unused")
	var translatableName: TranslatableText
		get() = graph!!.name.translation
		set(value) {
			graph!!.name = Name(value)
		}

	var description: TranslatableText
		get() = graph!!.description.translation
		set(value) {
			graph!!.description = Description(value)
		}

	@Suppress("unused") // Reflection
	open var overallPropagationDelay: Long?
		get() = graph?.overallPropagationDelay
		set(value) {
			graph?.let {
				it.overallPropagationDelay = value
			}
		}

	@Suppress("unused") // Reflection
	var effectivePropagationDelay: Long
		get() = graph!!.effectivePropagationDelay
		set(value) {
			graph!!.effectivePropagationDelay = value
		}

	var script: ScriptProperty
		get() = ScriptProperty(graph!!.script)
		set(value) {
			graph!!.script = value.script
		}

	@Suppress("unused")
	var purelyScripted: Boolean
		get() = graph!!.purelyScripted
		set(value) {
			graph!!.purelyScripted = value
		}

	/** ---- [GraphView] interface */

	override val allowMultipleOutputsPerNet: Boolean get() = false

	override var snapper: Snapper? = null

	override var scenarios: Scenarios = ScenariosImpl(this, eventBus)

	override var usecases: Usecases = UsecasesImpl(this, eventBus)

	override var currentScenario: Scenario? = null
		set(value) {
			if (value == field) {
				return
			}
			field = value
			if (value != null) {
				LOG.trace("Scenario '${value.name}' set in Graph '$name'")
			} else {
				LOG.trace("No current Scenario in Graph '$name'")
			}
			eventBus.post(ScenarioEvent(this, value))
		}

	override var currentScenarioStep: ScenarioStep? = null
		set(value) {
			if (value == field) {
				return
			}
			if (value != null && currentScenario == null) {
				throw IllegalStateException("ScenarioStep without Scenario")
			}
			val oldValue = field
			field = value
			if (value != null) {
				LOG.trace("ScenarioStep '${value.name}' of Scenario '${currentScenario!!.name}' set in Graph '$name'")
			} else {
				LOG.trace("No current ScenarioStep in Graph '$name'")
			}
			eventBus.post(ScenarioStepEvent(this, oldValue, value))
		}

	override fun getWithModelId(modelId: Int): GraphElementView<*>? = drawables.firstOrNull { it.model.id == modelId }

	override fun bind(deep: Boolean) {
		for (graphElementView in drawables) {
			graphElementView.bind(this, deep)
		}
	}

	override fun executionStart(signalHandler: SignalHandler) {
		drawables.filterIsInstance<ActorView>().forEach { it.executionStarted(signalHandler) }
		scenarios.executionStart(this, signalHandler)
		usecases.executionStart(this, signalHandler)
	}

	override fun executionStartDone(signalHandler: SignalHandler) {
		drawables.filterIsInstance<ActorView>().forEach { it.executionStartDone(signalHandler) }
	}

	override fun executionStop(signalHandler: SignalHandler) {
		drawables.filterIsInstance<ActorView>().forEach { it.executionStopped(signalHandler) }
	}

	override fun cloneForExistingModel(model: Graph): GraphView {
		LOG.trace("clone '${model.name}'for existing model")
		val clone = StorableCloner.newClone(
			this,
			GraphGlobalIdentityProvider(model)
		)
		clone.graph = model
		return clone
	}

	override fun getVerticeView(name: String): VerticeView<*>? {
		return getDrawables { it is VerticeView<*> && it.model.name == name }.firstOrNull() as VerticeView<*>?
	}

	override fun getVerticeViews(): ImmutableList<VerticeView<*>> {
		cachedVerticeViews?.let { return it }
		val result = ArrayList<VerticeView<*>>()
		for (drawable in drawables) if (drawable is VerticeView<*>) result.add(drawable)
		return result.toImmutableList().also { cachedVerticeViews = it }
	}

	override fun getEdgeViews(): ImmutableList<EdgeView<*>> {
		cachedEdgeViews?.let { return it }
		val result = ArrayList<EdgeView<*>>()
		for (drawable in drawables) if (drawable is EdgeView<*>) result.add(drawable)
		return result.toImmutableList().also { cachedEdgeViews = it }
	}

	override fun getEdgeView(port: Port<*>, ignoredEdgeView: EdgeView<*>?): EdgeView<*>? {
		return getEdgeViews().firstOrNull {
			(ignoredEdgeView == null || ignoredEdgeView !== it) &&
			(it.origin?.port === port || it.destination?.port === port) }
	}

	override fun getNodeViews(): ImmutableList<NodeView<*>> =
		getDrawables { it is NodeView<*> }.map { it as NodeView<*> }.toImmutableList()

	override fun getGraphPortView(portName: String): GraphPortView<*>? {
		return getDrawable { it is GraphPortView<*> && it.model.name == portName } as GraphPortView<*>?
	}

	override fun getGraphPortViews(): ImmutableList<GraphPortView<*>> {
		return getDrawables { it is GraphPortView<*> }.map { it as GraphPortView<*> }.toImmutableList()
	}

	override fun getControlViewSources(): ImmutableList<ControlViewSource<Vertice>> {
		@Suppress("UNCHECKED_CAST")
		return getDrawables { it is ControlViewSource<*> } as ImmutableList<ControlViewSource<Vertice>>
	}

	override fun getControlViewSource(controlId: String): ControlViewSource<Vertice>? {
		@Suppress("UNCHECKED_CAST")
		return getDrawable { it is ControlViewSource<*> && it.controlId == controlId } as ControlViewSource<Vertice>?
	}

	override fun getElementViews(element: GraphElement): ImmutableList<GraphElementView<*>> {
		return getDrawables { it.model == element }
	}

	override fun getSubGraphVerticeViews(): ImmutableList<SubGraphVerticeView<*>> {
		return getDrawables { it is SubGraphVerticeView<*> }.map { it as SubGraphVerticeView<*> }.toImmutableList()
	}

	override fun handleDetached(detached: Boolean) { }

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		writer.writeStorables("netViews", netViewMap.values.iterator())
		if (!scenarios.isEmpty) {
			writer.writeStorable("scenarios", scenarios)
		}
		if (!usecases.isEmpty) {
			writer.writeStorable("usecases", usecases)
		}
		super.write(writer)
	}

	override fun read(reader: StoreReader) {
		netViewMap.clear()
		for (netView in reader.readStorables<Storable>("netViews")) {
			reader.requestResolution(this, Reference(
				name = "netView",
				additionalInfo = netView,
				resolveAfter = listOf(reader.getGlobalId(netView))
			))
		}
		if (reader.hasElement("scenarios")) {
			scenarios = reader.readStorable("scenarios") as Scenarios
			scenarios.graphView = this
		}
		if (reader.hasElement("usecases")) {
			usecases = reader.readStorable("usecases") as Usecases
			usecases.graphView = this
		}
		super.read(reader)
	}

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		if (reference.name == "netView") {
			@Suppress("UNCHECKED_CAST")
			val resolvedNetView = reference.additionalInfo as NetView<Any>

			// If NetViewElements are resolved BEFORE a NetView, a corresponding dummy NetView already
			// exists in netViewMap and must be replaced by the one just read and resolved, because that one
			// holds the essential properties.
			netViewMap[resolvedNetView.net]?.let { existingNetView ->
				existingNetView.getElements().forEach { resolvedNetView.add(it) }
				netViewMap.remove(existingNetView.net)
			}

			addNetView(resolvedNetView)
		}
		super.resolve(reference, referenceResolver)
	}

	/** ---- [Drawable] interface */

	override fun accept(visitor: HierarchyVisitor): Boolean {
		if (visitor.visitEnter(this)) {
			if (!graph!!.accept(visitor)) {
				return visitor.visitLeave(this)
			}
			super.accept(visitor)
		}
		return visitor.visitLeave(this)
	}

	/** ---- [Drawing] interface */

	override fun dispose() {
		for (graphElementView in drawables) {
			graphElementView.dispose()
		}
		scenarios.dispose()
		usecases.dispose()
	}

	// ---- [DrawableContainerImpl] */

	/**
	 * Returns first all non-vertex elements and then all [VerticeView]s, so that [EdgeView]s don't
	 * overwrite [VerticeView] boundaries when being connected to them.
	 * Simple [Component]s such as [RectangleComponent]s also stay behind [VerticeView]s so they can serve
	 * as subsystem boundaries. Stacking order is preserved within both groups.
	 */
	override fun drawablesInDrawingOrder(): List<GraphElementView<*>> {
		cachedDrawingOrder?.let { return it }
		// Preserve stacking within both groups, rebuilding only after structural or stacking changes.
		val all = super.drawablesInDrawingOrder()
		val drawables = ArrayList<GraphElementView<*>>(all.size)
		for (drawable in all) if (drawable !is VerticeView<*>) drawables.add(drawable)
		for (drawable in all) if (drawable is VerticeView<*>) drawables.add(drawable)
		cachedDrawingOrder = drawables
		return drawables
	}

	override fun invalidateDrawingOrder() {
		super.invalidateDrawingOrder()
		cachedDrawingOrder = null
		cachedVerticeViews = null
		cachedEdgeViews = null
	}

	override fun provideInputEventHandler(): DrawableBagInputEventHandler<GraphElementView<*>, InputEventContext> {
		if (inputEventHandler == null) {
			inputEventHandler = GraphViewInputEventHandler()
		}
		@Suppress("UNCHECKED_CAST")
		return inputEventHandler as DrawableBagInputEventHandler<GraphElementView<*>, InputEventContext>
	}

	/** Overridden in order to add the [GraphElement] to the [Graph] that this [GraphView] displays.*/
	override fun add(drawable: GraphElementView<*>, index: Int): DrawableContainer<GraphElementView<*>> {
		if (!contains(drawable)) {
			if (!resolvingFromStore) {
				graph?.add(drawable.model)
			}
			if (drawable is NetViewElement<*>) {
				@Suppress("UNCHECKED_CAST")
				addNetViewElement(drawable as NetViewElement<Any>)
			}
			return super.add(drawable, index)
		}
		return this
	}

	/** Overridden in order to remove the [GraphElement] from the [Graph] that this [GraphView] displays.*/
	override fun remove(drawable: Drawable): DrawableContainer<GraphElementView<*>> {
		if (graph != null && drawable is GraphElementView<*>) {
			if (getElementViews(drawable.model).size == 1) {
				graph!!.remove(drawable.model)
			}
			if (drawable is NetViewElement<*>) {
				@Suppress("UNCHECKED_CAST")
				removeNetViewElement(drawable as NetViewElement<Any>)
			}
			inputEventHandler?.graphElementViewRemoved()
		}
		return super<DrawingImpl>.remove(drawable)
	}

	override fun clear(): DrawableContainer<GraphElementView<*>> {
		super.clear()
		if (graph != null) {
			// graph should only be `null` during deserialization
			graph!!.clear()
		}
		return this
	}

	/** ---- [GraphViewImpl] */

	/** Only needed for testing.*/
	fun getNetViewCount(net: Net<*>): Int = netViewMap.filterKeys { it === net }.size

	/** Only needed for testing.*/
	fun getNetViewMap(): Map<Net<Any>, NetView<Any>> = netViewMap.toMap()

	private fun addNetView(netView: NetView<Any>) {
		if (!netViewMap.containsKey(netView.net)) {
			netViewMap[netView.net] = netView
		}
	}

	override val netViewsCount: Int get() = netViewMap.size

	override fun removeNetView(netView: NetView<*>) {
		netViewMap.remove(netView.net)
	}

	private fun addNetViewElement(elem: NetViewElement<Any>) {
		var netView = netViewMap[elem.net]
		if (netView == null) {
			netView = elem.netView?.clone() ?: NetViewImpl(elem.net!!)
			addNetView(netView)
		}
		netView.add(elem)
	}

	private fun removeNetViewElement(elem: NetViewElement<Any>) {
		val netView = netViewMap[elem.net]
		if (netView != null) {
			netView.remove(elem)
			if (netView.isEmpty) {
				removeNetView(netView)
			} else {
				if (elem is NodeView<*>) {
					val partitionedNetViews = NetViewPartitioner(netView).partition()
					if (partitionedNetViews.isNotEmpty()) {
						LOG.trace("Partitioned NetView into ${partitionedNetViews.size} new NetViews")
						removeNetView(netView)
						graph?.remove(netView.net)
						partitionedNetViews.forEach {
							if (!it.isEmpty) {
								graph?.add(it.net)
								@Suppress("UNCHECKED_CAST")
								addNetView(it as NetView<Any>)
							}
						}
					}
				}
			}
		}
	}
}
