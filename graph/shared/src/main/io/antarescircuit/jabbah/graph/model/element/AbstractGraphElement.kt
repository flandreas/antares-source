package io.antarescircuit.jabbah.graph.model.element

import io.antarescircuit.jabbah.base.HierarchyVisitor
import io.antarescircuit.jabbah.base.event.VetoException
import io.antarescircuit.jabbah.base.event.VetoHandler
import io.antarescircuit.jabbah.edit.model.text.description.Describable
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.edit.model.text.description.observableDescription
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.ActorImpl
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.graph.MetaGraphRepository
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.param.LongValueExpression
import io.antarescircuit.jabbah.io.*
import kotlin.concurrent.Volatile

/**
 * Abstract base implementation of the [GraphElement] interface.
 */
abstract class AbstractGraphElement : ActorImpl(), GraphElement, Describable {

	/**
	 * Holds `null` (0 listeners), a single [GraphElementListener], or a mutable [ArrayList] of listeners when more
	 * than one is attached. Stored in one volatile reference so promotion/demotion is atomic for concurrent readers.
	 */
	@Volatile
	private var listenersState: Any? = null

	/** The simulation events that all listeners ignore while the simulation hides its state, see [stateChanged]. */
	@Volatile
	private var ignoredSimulationEvents = IgnoredSimulationEvents.NONE

	protected open val storePropagationDelay: Boolean get() = true

	override var description: Description by observableDescription(Description("")) { stateChanged() }

	/** ---- [GraphElement] interface */

	override var id: Int = 0

	override val diagnosticName: String get() = "$type ($id)"

	override val isError: Boolean get() = executionError != null || designError != null

	override val designError: DesignError? = null

	override fun accept(visitor: HierarchyVisitor): Boolean {
		return visitor.visit(this)
	}

	override fun notifyStateChanged() {
		stateChanged(null)
	}

	@Suppress("UNCHECKED_CAST")
	override fun addGraphElementListener(l: GraphElementListener) {
		when (val state = listenersState) {
			null -> {
				ignoredSimulationEvents = l.ignoredSimulationEvents
				listenersState = l
			}
			is ArrayList<*> -> {
				val list = state as ArrayList<GraphElementListener>
				if (!list.contains(l)) {
					list.add(l)
					updateIgnoredSimulationEvents()
				}
			}
			else -> {
				val existing = state as GraphElementListener
				if (existing != l) {
					val newList = ArrayList<GraphElementListener>(2)
					newList.add(existing)
					newList.add(l)
					ignoredSimulationEvents = existing.ignoredSimulationEvents and l.ignoredSimulationEvents
					listenersState = newList
				}
			}
		}
	}

	@Suppress("UNCHECKED_CAST")
	override fun removeGraphElementListener(l: GraphElementListener) {
		when (val state = listenersState) {
			null -> {}
			is ArrayList<*> -> {
				val list = state as ArrayList<GraphElementListener>
				if (list.remove(l)) {
					if (list.size == 1) {
						listenersState = list[0]
					} else if (list.isEmpty()) {
						listenersState = null
					}
					updateIgnoredSimulationEvents()
				}
			}
			else -> {
				if (state == l) {
					listenersState = null
					ignoredSimulationEvents = IgnoredSimulationEvents.NONE
				}
			}
		}
	}

	/** Recomputes cached [ignoredSimulationEvents] when a listener's filter changes (e.g. SubGraph display mode). */
	fun refreshIgnoredSimulationEvents() {
		updateIgnoredSimulationEvents()
	}

	@Suppress("UNCHECKED_CAST")
	private fun updateIgnoredSimulationEvents() {
		when (val state = listenersState) {
			null -> ignoredSimulationEvents = IgnoredSimulationEvents.NONE
			is ArrayList<*> -> {
				val list = state as ArrayList<GraphElementListener>
				if (list.isEmpty()) {
					ignoredSimulationEvents = IgnoredSimulationEvents.NONE
					return
				}
				var ignored = IgnoredSimulationEvents.ALL
				for (i in 0 until list.size) {
					ignored = ignored and list[i].ignoredSimulationEvents
				}
				ignoredSimulationEvents = ignored
			}
			else -> ignoredSimulationEvents = (state as GraphElementListener).ignoredSimulationEvents
		}
	}

	override fun bind(deep: Boolean, repository: MetaGraphRepository) { }

	override fun formNet(signalHandler: SignalHandler) {
		// empty
	}

	override fun graphParamsChanged(graph: Graph) {
		(propagationDelay as? LongValueExpression)?.let { it.evaluateIn(graph)?.let { pd -> propagationDelay = pd  } }
	}

	/** ---- [Storable] interface */

	override var isReading: Boolean = false
	override var cachedIdentityHash: Int = 0

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		// empty
	}

	override fun write(writer: StoreWriter) {
		writer.writeInt("id", id)
		if (storePropagationDelay) {
			LongValueExpression.write("delay", propagationDelay, writer)
		}
		description.write("desc", writer)
	}

	override fun read(reader: StoreReader) {
		id = reader.readInt("id")
		if (storePropagationDelay) {
			propagationDelay = LongValueExpression.read("delay", reader)
		}
		description = Description.read("desc", reader)
		// Add an artificial resolution request so that views can request to be resolved AFTER this model
		reader.requestResolution(this, Reference(name = "modelId"))
	}

	/** ---- [AbstractGraphElement] */

	/**
	 * Notifies all registered [GraphElementListener]s that the state of this [GraphElement] has changed.
	 * @param signalHandler the [SignalHandler] if the change occurred during simulation
	 * @param reason indicates the kind of change so listeners can take appropriate action
	 * @param argument optional context object that might be used by the view object to handle the state change (e.g. the Graph)
	 */
	@Suppress("UNCHECKED_CAST")
	protected fun stateChanged(signalHandler: SignalHandler? = null, reason: String? = null, argument: Any? = null) {
		val state = listenersState ?: return
		if (state is ArrayList<*> && state.isEmpty()) return
		if (signalHandler != null) {
			val ignored = ignoredSimulationEvents
			if (ignored != IgnoredSimulationEvents.NONE &&
				(ignored == IgnoredSimulationEvents.ALL || (ignored and IgnoredSimulationEvents.of(reason)) != 0) &&
				(if (signalHandler is SchedulerImpl) signalHandler.isStateHidden else (signalHandler.isStateHidden || IgnoredSimulationEvents.isStateHidden(signalHandler)))
			) {
				// All listeners would ignore this event
				return
			}
		}
		val event = GraphElementEvent(this, signalHandler, reason, argument)
		if (state is ArrayList<*>) {
			val list = state as ArrayList<GraphElementListener>
			// Tuning: Index loop avoids iterator allocation on the hot path
			var i = 0
			while (i < list.size) {
				list[i].stateChanged(event)
				i++
			}
		} else {
			(state as GraphElementListener).stateChanged(event)
		}
	}

	/**
	 * Implements two-phase vetoable [GraphElementEvent] handling.
	 *
	 * First let all registered [GraphElementListener] check whether they would accept [event] by calling
	 * [GraphElementListener.checkStateChange]. If any of them throws [VetoException], [vetoHandler] is called,
	 * otherwise [GraphElementListener.stateChanged] is called on all [GraphElementListener]s, and finally[successHandler] gets called to give this [GraphElement] a chance to update its state.
	 */
	@Suppress("UNCHECKED_CAST")
	protected fun vetoableStateChanged(event: GraphElementEvent, successHandler: VetoHandler<Any>, vetoHandler: VetoHandler<VetoException>) {
		try {
			when (val state = listenersState) {
				null -> {}
				is ArrayList<*> -> {
					val snapshot = (state as ArrayList<GraphElementListener>).toList()
					snapshot.forEach { it.checkStateChange(event) }
					snapshot.forEach { it.stateChanged(event) }
				}
				else -> {
					val single = state as GraphElementListener
					single.checkStateChange(event)
					single.stateChanged(event)
				}
			}
			successHandler(event)
		} catch (e: VetoException) {
			vetoHandler(e)
		}
	}
}