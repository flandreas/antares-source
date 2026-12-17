package io.antarescircuit.jabbah.graph.model.vertice

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.collection.ImmutableList
import io.antarescircuit.jabbah.base.collection.toImmutableList
import io.antarescircuit.jabbah.base.dsl.ExternalFunction
import io.antarescircuit.jabbah.base.dsl.Interpreter
import io.antarescircuit.jabbah.base.dsl.Memory
import io.antarescircuit.jabbah.base.dsl.ScriptMetaData
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.model.text.description.Name
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.execution.actor.ActorState
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.MetaGraphRepository
import io.antarescircuit.jabbah.graph.dsl.GraphDslInterpreter
import io.antarescircuit.jabbah.graph.library.Library
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import io.antarescircuit.jabbah.graph.model.net.CombinedNet
import io.antarescircuit.jabbah.graph.model.net.NetCombiner
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileStorable
import io.antarescircuit.jabbah.graph.model.param.GraphParamValue
import io.antarescircuit.jabbah.graph.model.param.GraphParamValues
import io.antarescircuit.jabbah.graph.model.semantic.GraphSemantic
import io.antarescircuit.jabbah.graph.model.vertice.GraphReferenceState.*
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.BrokenReferenceView
import io.antarescircuit.jabbah.io.*

/** Represents the possible states of a [GraphReference]. */
private enum class GraphReferenceState {

	/** The [Graph] has not yet been loaded.*/
	OPEN,

	/** Successfully loaded.*/
	RESOLVED,

	/** Tried to load the [Graph], but the reference was broken.*/
	BROKEN
}

/**
 * Used by [SubGraphVerticeRef] for deferred referencing of its [Graph].
 * In addition, remembers whether a [Graph] could not be loaded due to a
 * broken reference, if the referenced [Graph] had been deleted in the meantime.
 */
private data class GraphReference(
	val state: GraphReferenceState,
	val graph: Graph?
) {
	companion object {
		fun open(): GraphReference = GraphReference(OPEN, null)
		fun resolved(graph: Graph): GraphReference = GraphReference(RESOLVED, graph)
		fun broken(): GraphReference = GraphReference(BROKEN, null)
	}
}

/** Explicit interface of [SubGraphVerticeRef] primarily for mocking in tests.*/
interface SubGraphVerticeRefIF : SubGraphVertice, NetCombiner {
	val graphType: GraphType
	val paramValues: GraphParamValues
}

/**
 * Passed into [Interpreter.interpret] as params to be used by [ExternalFunction]s.
 */
data class SubGraphFunctionContext(
	val data: GraphActorData,
	val actor: Actor?,
	val signalHandler: SignalHandler?
)

/**
 * Thrown by [SubGraphVerticeRef] when accessing the [Graph] it referenced,
 * but that [Graph] doesn't exist, because it has been deleted.
 */
class BrokenReferenceException : RuntimeException("Broken reference to subgraph")

/**
 * A [SubGraphVertice] implementation that is part of one [Graph] and references another [Graph] in the [Library].
 */
class SubGraphVerticeRef(
	override var graphUUID: UUID? = null,
	override var graphType: GraphType = GraphModelModule.defaultGraphType,
	private val repository: MetaGraphRepository = LibraryModule.libraryHolder
) : CalculatingVertice(CALCULATOR), SubGraphVerticeRefIF {

	companion object {

		private val LOG by logger(SubGraphVerticeRef::class)

		private val BROKEN_REFERENCE_NAME = Name(BrokenReferenceView.NAME)

		const val REASON_GRAPH_PARAM_CHANGED = "graphParamChanged"

		val CALCULATOR = object : VerticeCalculator<SubGraphVerticeRef> {
			override fun calculate(vertice: SubGraphVerticeRef, data: GraphActorData, signalHandler: SignalHandler) {
				if (data.isInput && !vertice.isDeepExecution(signalHandler.isDeepExecution)) {
					vertice.runExecutionScript(data, vertice, signalHandler)
				}
			}
		}

		/** Creates a new [SubGraphVerticeRef] using the data in the specified [SubGraphVertice].*/
		fun fromSubGraphVertice(
			graphType: GraphType,
			subGraphVertice: SubGraphVertice,
			repository: MetaGraphRepository
		): SubGraphVerticeRef {
			val verticeRef = SubGraphVerticeRef(null, graphType, repository)
			verticeRef.fillFrom(subGraphVertice)
			return verticeRef
		}
	}

	private var graphReference = GraphReference.open()

	/**
	 * Instantiated for execution purposes if demanded by [GraphType.needsGraphViewForExecution]
	 * at the moment when [graphReference] is instantiated.
	 */
	private var graphView: GraphView? = null

	/** Can be set during [read] if reference to [MetaGraph] is broken. */
	private var _designError: DesignError? = null

	val hasDesignError: Boolean get() = designError != null

	/** Interprets the script in [Graph.script] during execution (if required by system parameters). */
	private var interpreter: Interpreter? = null
	private var activationRecord: SubGraphVerticeRefActivationRecord? = null

	override var paramValues = GraphParamValues()
		private set(value) {
			field = value
			getGraphIfPresent()?.let {
				it.parameterValues = field
			}
			synchronizePorts()
			stateChanged(null, REASON_GRAPH_PARAM_CHANGED)
		}

	private val executionMetaData by lazy {
		ScriptMetaData(type, Translations.getString("graph.property.GraphViewImpl.script.name"))
	}

	override var propagationDelay: LongValue
		get() {
			val propDelay = paramValues.firstOrNullWithSemantic(GraphSemantic.PropagationDelay)?.value
			if (propDelay is LongValue) {
				return propDelay
			}
			return super.propagationDelay
		}
		set(value) {
			super.propagationDelay = value
		}

	/** ---- [GraphElement] interface */

	override val designError: DesignError? get() = _designError

	override val type: String get() =
		graphUUID?.let {
			LibraryModule.libraryHolder.getOptionalMetaGraph(it)?.name ?: BROKEN_REFERENCE_NAME.value
		} ?: BROKEN_REFERENCE_NAME.value

	fun handleTypeChanged() {
		stateChanged(null, Vertice.STATE_CHANGE_TYPE)
	}

	private var _typeDesc: String? = null
	override val typeDesc: String? get() = _typeDesc

	override fun accept(visitor: HierarchyVisitor): Boolean {
		if (visitor.visitEnter(this)) {
			graphReference.graph?.accept(visitor)
		}
		return visitor.visitLeave(this)
	}

	override fun graphParamsChanged(graph: Graph) {
		super.graphParamsChanged(graph)
		var newParamValues: GraphParamValues = paramValues
		var changed = false
		for (paramValue in paramValues.values) {
			newParamValues = newParamValues.withValue(paramValue.evaluateIn(graph))
			changed = true
		}
		if (changed) {
			paramValues = newParamValues
		}
	}

	/** ---- [SubGraphVertice] */

	override var graphName: Name
		get() = graphUUID?.let { LibraryModule.libraryHolder.getMetaGraph(it).graph.model!!.name } ?: BROKEN_REFERENCE_NAME
		set(@Suppress("UNUSED_PARAMETER") value) {}

	override fun <T : Any> propagateOutput(outputPort: SubGraphOutputPort<T>, signal: T, signalHandler: SignalHandler) {
		if (LOG.isTraceEnabled()) {
			LOG.trace("propagateOutput for Output '${outputPort.name}'")
		}
		if (state == ActorState.Waiting) {
			signalHandler.actPrematurely(this, null)
		}
		outputPort.setOutgoingSignalBuffered(signal, signalHandler)
		outputChanged(outputPort, signalHandler)
	}

	/** ---- [Storable] interface */

	override val storesName: Boolean get() = false

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writeString("uuid", graphUUID!!.id)
		writer.writeString("type", graphType.customName)
		if (paramValues.isNotEmpty) {
			writer.writeStorable("params", paramValues)
		}
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		graphUUID = UUID(reader.readString("uuid"))

		reader.requestResolution(this, Reference("metaGraph"))

		// Establish GraphParamValues AFTER GraphElements have been read
		if (reader.hasElement("params")) {
			//paramValues = reader.readStorable("params")
			reader.requestResolution(this, Reference("params", additionalInfo = reader.readStorable("params")))
		}
		graphType = if (reader.hasAttribute("type")) {
			GraphModelModule.graphTypeRegistry.withCustomName(reader.readString("type"))
		} else {
			// Backward compatibility
			GraphModelModule.defaultGraphType
		}
	}

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		super.resolve(reference, referenceResolver)

		if (reference.name == "params") {
			paramValues = reference.additionalInfo as GraphParamValues
		}

		if (reference.name == "metaGraph") {
			val metaGraph = repository.getOptionalMetaGraph(graphUUID!!)
			if (metaGraph != null) {
				name = metaGraph.name
				fillFrom(metaGraph.containerDrawing.createSubGraphVertice())

				if (paramValues.isNotEmpty) {
					getGraph().parameterValues = paramValues
					synchronizePorts()
				}

				if (metaGraph.graph.model!!.overallPropagationDelay != null) {
					propagationDelay = LongValueImpl(metaGraph.graph.model!!.overallPropagationDelay!!)
				} else if (metaGraph.graph.model!!.calculatedPropagationDelay != null) {
					propagationDelay = LongValueImpl(metaGraph.graph.model!!.calculatedPropagationDelay!!)
				}
			} else {
				// Broken reference to library component
				LOG.warn("broken reference $graphUUID")
				_designError = DesignError(Translations.getString("graph.designError.brokenSubGraphRef.text"))
				graphReference = GraphReference.broken()
			}
		}
	}

	/** ---- [Actor] */

	override fun executionInitialize(signalHandler: SignalHandler) {
		super.executionInitialize(signalHandler)
		if (!hasDesignError) {
			if (isDeepExecution(signalHandler.isDeepExecution)) {
				graphReference.graph?.executionInitialize(signalHandler)
			}
		}
	}

	override fun executionInitializeNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
		super.executionInitialize(signalHandler)
		if (!hasDesignError) {
			if (isDeepExecution(signalHandler.isDeepExecution)) {
				graphReference.graph?.executionInitialize(signalHandler, nonVolatileData)
			}
		}
	}

	override fun executionStart(signalHandler: SignalHandler) {
		super.executionStart(signalHandler)
		if (!hasDesignError) {
			// Establish start signals of unconnected inputs
			getInputs()
				.filter {
					!it.isConnected && it.unconnectedStartValue != null
				}
				.forEach {
					it.applyUnconnectedStartValue(signalHandler)
				}

			if (isDeepExecution(signalHandler.isDeepExecution)) {
				graphReference.graph?.executionStart(signalHandler, graphView)
			} else {
				interpreter = createInterpreter(signalHandler)
				if (interpreter is GraphDslInterpreter) {
					(interpreter as GraphDslInterpreter).executionStarted()
				}
				requestActingAfter(signalHandler, propagationDelay.value, createActorData(null))
			}
		}
	}

	/**
	 * Adds a global context [SubGraphVerticeRefActivationRecord] to the created [Interpreter] that
	 * allows scripts to access input and output values as variables.
	 */
	private fun createInterpreter(signalHandler: SignalHandler): Interpreter? {
		return repository.getContainerLibraryElement(graphUUID!!).let { cle ->
			cle?.executionScriptAST?.let { ast ->
				val record = GraphModelModule.subGraphVerticeRefActivationRecordFactory(this, signalHandler)
				activationRecord = record
				BaseModule.interpreterFactory(
					ast,
					Memory(record))
			}
		}
	}

	override fun actImpl(signalHandler: SignalHandler, data: ActorData) {
		if ((data as GraphActorData).isInput && !isDeepExecution(signalHandler.isDeepExecution)) {
			super.actImpl(signalHandler, data)
		}
		// With deep execution, no execution logic by the [SubGraphVerticeRef] has to take place.
		// In particular, the OutputPort must NOT be flushed, because that would lead to outgoing signal animations
		// even before the inner Graph has been executed.
		// Note however that acting MUST have been requested by inputChanged() even if it supposed to do nothing, because
		// only this triggers execution animations of the [SubGraphVerticeRef] on the view level.
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		super.executionStopped(signalHandler)
		if (graphReference.state != BROKEN && isDeepExecution(signalHandler.isDeepExecution)) {
			graphReference.graph?.executionStopped(signalHandler)
		}
	}

	override fun executionStoppedNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
		if (isDeepExecution(signalHandler.isDeepExecution)) {
			val relativeData: NonVolatileStorable? = nonVolatileData?.let { NonVolatileStorable(id) }
			graphReference.graph?.executionStopped(signalHandler, relativeData)
			if (relativeData?.hasChildren == true) {
				nonVolatileData.addChild(relativeData)
			}
		}
	}

	override fun formNet(signalHandler: SignalHandler) {
		super.formNet(signalHandler)
		if (!hasDesignError) {
			if (isDeepExecution(signalHandler.isDeepExecution)) {
				graphReference.graph?.formNet(signalHandler)
			}
		}
	}

	private fun runExecutionScript(data: GraphActorData, actor: Actor, signalHandler: SignalHandler) {
		activationRecord?.withInputSnapshot(data) {
			interpreter?.interpretCatching(executionMetaData, params = SubGraphFunctionContext(data, actor, signalHandler))
		}
	}

	/** ---- [AbstractVertice] */

	override fun inputChanged(input: InputPort<*>, signalHandler: SignalHandler, force: Boolean) {
		if (isDeepExecution(signalHandler.isDeepExecution)) {
			@Suppress("UNCHECKED_CAST")
			val graphInput = (input as SubGraphInputPort<Any>).graphInput

			if (signalHandler.isLogTrace) signalHandler.logActorTrace(this) {
				"input port ${input.portId} of SubGraphVertice changed to ${input.getIncomingSignal()}"
			}
			if (graphInput != null) {
				val innerGraph = ensureGraph()
				val incoming = input.getIncomingSignal()
				val converted = if (graphType === innerGraph.type) {
					incoming
				} else {
					graphType.adaptTo<Any, Any>(innerGraph.type).convertIncomingSignal(incoming)
				}
				graphInput.setIncomingSignal(converted, signalHandler, force)
			}
			// During interactive deep execution, scheduling acting on SubGraphVerticeRef only drives glow animations
			// or single-step breakpoints; skip the no-op round-trip when neither can observe it (keep it for controlled
			// runs so testcase propagation-delay measurements preserve exact queue drain time).
			if (signalHandler.isStateHidden && !signalHandler.isControlledTime && !hasActiveActorListener() && !signalHandler.isLogTrace) {
				stateChanged(signalHandler, Vertice.STATE_CHANGE_INPUT)
				return
			}
		} else if (input.samplesInputsOnArrival && !signalHandler.isInitializationEvent) {
			// Preserve the inputs from this event even if they change before scheduled execution.
			// Startup events must read settled inputs, not capture transient initialization values.
			requestActingAfter(signalHandler, propagationDelay.value, SampledGraphActorData.fromPorts(input, getPorts(), force))
			stateChanged(signalHandler, Vertice.STATE_CHANGE_INPUT)
			return
		}
		// This will eventually call the VerticeCalculator which will execute the script (if not deeply executing).
		// Even if deeply executing, we need to request acting, because only that will initiate
		// calculation animations for this [SubGraphVerticeRef] on the view layer.
		super.inputChanged(input, signalHandler, force)
	}

	/** ---- [SubGraphVertice] */

	override fun getGraphIfPresent(): Graph? = graphReference.graph

	override fun getGraphIfNotBroken(): Graph? {
		return when (graphReference.state) {
			OPEN -> ensureGraph()
			RESOLVED -> graphReference.graph
			BROKEN -> null
		}
	}

	override fun bind(deep: Boolean, repository: MetaGraphRepository) {
		super.bind(deep, repository)
		if (!hasDesignError && isDeepExecution(deep)) {
			ensureGraph().bind(deep, repository)
		}
	}

	override fun getGraph(): Graph {
		return ensureGraph()
	}

	private fun ensureGraph(): Graph {
		if (graphReference.graph != null) {
			return graphReference.graph!!
		}

		if (graphReference.state == BROKEN) {
			throw BrokenReferenceException()
		}

		val subMetaGraph = repository.getMetaGraph(graphUUID!!)
		graphReference = GraphReference.resolved(subMetaGraph.cloneGraphModel())

		if (graphReference.graph!!.type.needsGraphViewForExecution) {
			graphView = subMetaGraph.graph.graphView.cloneForExistingModel(graphReference.graph!!)
		}

		for (input in getSubGraphInputPorts()) {
			input.graphInput = graphReference.graph!!.getGraphInput(input.name!!)
			input.graphInput!!.subGraphInputPort = input
		}
		for (output in getSubGraphOutputPorts()) {
			val graphOutput = graphReference.graph!!.getGraphOutput<Any>(output.name!!)
			if (graphOutput != null) {
				graphOutput.subGraphOutputPort = output
			} else {
				LOG.error("Cannot find GraphOutput '${output.name}' in '${graphReference.graph!!.name}' (${graphReference.graph!!.uuid})")
				// TODO Throw exception for global error display
			}
		}

		return graphReference.graph!!
	}

	/** ---- [NetCombiner] */

	override fun <T : Any> createCombinedNetsFor(outputPort: OutputPort<T>, inputPort: InputPort<T>, signalHandler: SignalHandler): Collection<CombinedNet<T>> {
		if (!isDeepExecution(signalHandler.isDeepExecution)) {
			return emptyList()
		}
		val graphInput = ensureGraph().getGraphInput<T>(inputPort.name!!)
		val innerOutputPort = graphInput!!.getOutput<T>()
		val result = CombinedNet.createFor(innerOutputPort, signalHandler)

		result.forEach { it.replaceAccessPort(innerOutputPort, outputPort) }

		return result
	}

	override val isNetCombiner: Boolean
		get() = super.isNetCombiner && ensureGraph().type.isCombiningNets

	override fun requiresCombinedNets(signalHandler: SignalHandler): Boolean =
		!isDeepExecution(signalHandler.isDeepExecution) && (graphReference.graph == null || graphReference.graph!!.type.isCombiningNets)

	/** ---- [SubGraphVerticeRef] */

	val isBroken: Boolean get() = graphReference.state == BROKEN

	fun setParamValue(paramValue: GraphParamValue<*>) {
		val newParamValues = paramValues.withValue(paramValue)

		// First forward to Graph. Local update will then inform Views to sync their state,
		// which depends on the Graph.
		getGraph().parameterValues = newParamValues

		paramValues = newParamValues
	}

	private fun fillFrom(subGraphVertice: SubGraphVertice) {
		graphUUID = subGraphVertice.graphUUID

		_typeDesc = subGraphVertice.description.value

		for (port in subGraphVertice.getPorts()) {
			addPort(port, port.portId)
		}

		setDefaultParamValues()
	}

	fun isDeepExecution(deepExecution: Boolean): Boolean {
		val resolved = graphReference.graph
		if (resolved != null) {
			return !resolved.purelyScripted && deepExecution || StringUtils.isEmpty(resolved.script)
		}
		try {
			val model = repository.getMetaGraph(graphUUID!!).graph.model!!
			return !model.purelyScripted && deepExecution || StringUtils.isEmpty(model.script)
		} catch (_: IllegalArgumentException) {
			throw BrokenReferenceException()
		}
	}

	@Suppress("UNCHECKED_CAST")
	private fun getSubGraphInputPorts(): ImmutableList<SubGraphInputPort<Any>> =
		getInputs().map { it as SubGraphInputPort<Any> }.toImmutableList()

	@Suppress("UNCHECKED_CAST")
	private fun getSubGraphOutputPorts(): ImmutableList<SubGraphOutputPort<Any>> =
		getOutputs().map { it as SubGraphOutputPort<Any> }.toImmutableList()

	private fun setDefaultParamValues() {
		graphUUID?.let { uuid ->
			repository.getMetaGraph(uuid).graph.model?.parameterValues?.let {
				paramValues = it
			}
		}
	}

	private fun synchronizePorts() {
		if (paramValues.isNotEmpty && graphReference.state != BROKEN) {
			with(ensureGraph()) {
				for (port in getPorts()) {
					val graphPort = getGraphPort<Any>(port.name!!)
					if (graphPort != null && port is SubGraphPort<*>) {
						port.handleGraphPortChanged(graphPort)
					}
				}
			}
		}
	}
}
