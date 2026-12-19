package io.antarescircuit.jabbah.graph.model.net

import io.antarescircuit.jabbah.app.SystemMalfunctionEvent
import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.collection.ImmutableList
import io.antarescircuit.jabbah.base.event.PropertyChangeEvent
import io.antarescircuit.jabbah.base.event.PropertyChangeListener
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.execution.ExecutionError
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.element.AbstractGraphElement
import io.antarescircuit.jabbah.graph.model.port.PortImpl
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.io.*

/**
 * Standard implementation of the [Net] interface.
 */
open class NetImpl<T : Any> : AbstractGraphElement(), Net<T> {

	companion object {
		private val LOG by logger(NetImpl::class)
		private val type = Translations.getString("graph.styleType.edge.name")
		private val typeDesc = null
	}

	/** Internal representation of the [ports] property.*/
	private val _ports = mutableListOf<Port<T>>()

	/** Count of connected [OutputPort]s with non-null [OutputPort.weakBehaviour]. */
	private var weakOutputPortCount: Int = 0

	/** Cached check for whether any connected port has a [WeakOutputPortBehaviour] owner during execution. */
	private var hasWeakOwnerCache: Boolean = false
	private var weakOwnerCacheValid: Boolean = false

	private val portPropertyListener = PortPropertyListener()

	/**
	 * Set if any of the [Port] in this [NetImpl] could not be property resolved to its owning [Vertice].
	 * Only set while reading this [NetImpl] from persistence store. Represents a model inconsistency,
	 * and therefore a software bug to be notified as [SystemMalfunctionEvent].
	 */
	private var brokenRefDesignError: DesignError? = null

	/**
	 * The wires that may end at a port that doesn't exist (yet), of a sub-circuit whose circuit is missing, e.g. with
	 * its library. This net writes those connections back while the wires still end there, so that they come back with
	 * the circuit. Shared with the nets split off this one, as each source only reports the ports of its own net.
	 */
	private val unresolvedPortSources = mutableSetOf<UnresolvedPortSource>()

	/** ---- [GraphElement] interface */

	override val type: String get() = NetImpl.type
	override val typeDesc: String? get() = NetImpl.typeDesc
	override val designError: DesignError? get() = brokenRefDesignError

	/** ---- [Net] interface */

	/** Non-property variable to access field while allowing to override getter of [signal] in subclasses.*/
	private var _signal: T? = null

	override val signal: T?
		get() = _signal

	override var signalBuffer: T? = null

	override val portsCount: Int
		get() = _ports.size

	override val ports: ImmutableList<Port<T>>
		get() = ImmutableList(_ports)

	override val hasConflictingOutputs: Boolean
		get() = _ports
			.filter { it.portType == PortType.OUTPUT }
			.filterIsInstance<OutputPort<*>>()
			.filter { !it.customCanBeUndefined && !it.canBeUndefined }
			.size > 1

	override val weakOutputPorts: Collection<OutputPort<T>>
		get() = _ports.filterIsInstance<OutputPort<T>>().filter { it.weakBehaviour != null }

	override val hasWeakOutputPorts: Boolean
		get() = weakOutputPortCount > 0

	internal fun firstWeakOutputPortOrNull(): OutputPort<T>? {
		if (weakOutputPortCount == 0) return null
		for (i in 0 until _ports.size) {
			val port = _ports[i]
			@Suppress("UNCHECKED_CAST")
			if (port is OutputPort<*> && port.weakBehaviour != null) return port as OutputPort<T>
		}
		return null
	}

	internal fun revokeInputSignals() {
		for (i in 0 until _ports.size) {
			val port = _ports[i]
			if (port.portType.isInput) (port as InputPort<*>).revokeSignal()
		}
	}

	protected fun firstPortOrNull(): Port<T>? = if (_ports.isEmpty()) null else _ports[0]

	override fun canConnectTo(net: Net<*>, graphView: GraphView): Boolean {
		return _ports.all { it.portType.isInput || (it is OutputPort<*> && it.canConnectToNet(net, graphView)) }
	}

	override fun connect(port: Port<T>) {
		check(!_ports.contains(port)) { "Net $id already connected to port ${port.portId} of ${port.owner?.id}" }
		LOG.trace("connect ${port.portId}")
		_ports.add(port)
		if (port is OutputPort<*> && port.weakBehaviour != null) {
			weakOutputPortCount++
		}
		weakOwnerCacheValid = false
		port.connectTo(this)
		port.addPropertyChangeListener(portPropertyListener)

		stateChanged()
	}

	override fun unconnect(port: Port<*>) {
		if (!_ports.contains(port)) {
			// Make sure this appears in the info uploaded with the UnexpectedErrorService (which doesn't send the entire log)
			LOG.userTrail("### ERROR (Consistency): Net $id not connected to port ${port.portId} of ${port.owner?.id} ###")
		}
		LOG.trace("unconnect ${port.portId}")
		if (_ports.remove(port) && port is OutputPort<*> && port.weakBehaviour != null) {
			weakOutputPortCount--
		}
		weakOwnerCacheValid = false
		port.disconnect()
		port.removePropertyChangeListener(portPropertyListener)

		stateChanged()
	}

	override fun isConnectedWith(port: Port<out T>): Boolean {
		return _ports.contains(port)
	}

	override fun setSignal(signal: T?, origin: OutputPort<T>, immediatePort: OutputPort<T>, signalHandler: SignalHandler, force: Boolean) {
		signalBuffer = signal
		val data = StoringGraphActorData(origin, signal, immediatePort = immediatePort, force = force)
		requestActingAfter(signalHandler, 0, data)
	}

	override fun cloneEmpty(): Net<T> = NetImpl()

	override fun splitOff(ports: Set<Port<T>>): Net<T> {
		val newNet = cloneEmpty()
		(newNet as? NetImpl<*>)?.unresolvedPortSources?.addAll(unresolvedPortSources)
		this.ports
			.filter { ports.contains(it) }
			.forEach {
				unconnect(it)
				newNet.connect(it)
			}
		return newNet
	}

	override fun combine(other: Net<T>) {
		for (port in other.ports.toList()) {
			other.unconnect(port)
			connect(port)
		}
		if (other is NetImpl<*>) {
			unresolvedPortSources.addAll(other.unresolvedPortSources)
			other.unresolvedPortSources.clear()
		}
	}

	/** Registers [source] as one that may report connections of this net to ports that don't exist (yet). */
	fun addUnresolvedPortSource(source: UnresolvedPortSource) {
		unresolvedPortSources.add(source)
	}

	override fun activateBrokenRefError() {
		brokenRefDesignError = Net.BROKEN_REF_DESIGN_ERROR
	}

	/** ---- [Actor] interface */

	override fun executionInitialize(signalHandler: SignalHandler) {
		super.executionInitialize(signalHandler)
		_signal = null
		signalBuffer = null
		var hasWeakOwner = false
		for (i in 0 until _ports.size) {
			if (_ports[i].owner is WeakOutputPortBehaviour<*>) {
				hasWeakOwner = true
				break
			}
		}
		hasWeakOwnerCache = hasWeakOwner
		weakOwnerCacheValid = true
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		super.executionStopped(signalHandler)
		_signal = null
		signalBuffer = null
		weakOwnerCacheValid = false
	}

	override var executionError: ExecutionError?
		get() = super.executionError
		set(value) {
			if (value != super.executionError) {
				super.executionError = value
				stateChanged()
			}
		}

	protected fun updateSignal(value: T?) {
		_signal = value
		signalBuffer = _signal
	}

	@Suppress("UNCHECKED_CAST")
	override fun actingDone(signalHandler: SignalHandler, data: ActorData?) {
		super.actingDone(signalHandler, data)

		val newSignal: T?
		val changedPort: Port<*>?
		val force: Boolean
		if (data is StoringGraphActorData) {
			newSignal = data.signal as T?
			changedPort = data.changedPort
			force = data.force
		} else {
			val graphData = data as GraphActorData
			newSignal = graphData.getSignal(1)
			changedPort = graphData.changedPort
			force = graphData.force
		}
		updateSignal(newSignal)

		stateChanged(signalHandler, Net.STATE_CHANGE_SIGNAL)

		val size = _ports.size
		if (weakOwnerCacheValid && !hasWeakOwnerCache) {
			// Tuning: Most nets have no WeakOutputPortBehaviour owners; skip type checks on every port
			for (i in 0 until size) {
				val port = _ports[i]
				if (port is PortImpl<*>) {
					if (port.portType.isInput && port !== changedPort) {
						(port as PortImpl<T>).setIncomingSignal(signal, signalHandler, force)
					}
				} else if (port.portType.isInput && port !== changedPort) {
					(port as InputPort<T>).setIncomingSignal(signal, signalHandler, force)
				}
			}
		} else {
			for (i in 0 until size) {
				val port = _ports[i]
				if (port is PortImpl<*>) {
					val owner = port.owner
					val pt = port.portType
					if (pt.isOutput && owner is WeakOutputPortBehaviour<*> && owner.isWeekOutputPortBehaviour) {
						owner.handleNetChanged(signalHandler)
					} else if (pt.isInput && port !== changedPort) {
						(port as PortImpl<T>).setIncomingSignal(signal, signalHandler, force)
					}
				} else {
					val owner = port.owner
					if (port.portType.isOutput && owner is WeakOutputPortBehaviour<*> && owner.isWeekOutputPortBehaviour) {
						owner.handleNetChanged(signalHandler)
					} else if (port.portType.isInput && port !== changedPort) {
						(port as InputPort<T>).setIncomingSignal(signal, signalHandler, force)
					}
				}
			}
		}
	}

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		val portRefs = _ports.map { PortRef(it.owner, it.portId) } +
			unresolvedPortSources.flatMap { it.unresolvedPortsOf(this) }
		if (portRefs.isNotEmpty()) {
			writer.writeStorables("ports", portRefs.iterator())
		}
		if (brokenRefDesignError != null) {
			// Necessary to make this persistence because Graph is cloned before displayed
			writer.writeBoolean("brokenRefDesignError", true)
		}
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		for (portRef in reader.readStorables<PortRef>("ports")) {
			reader.requestResolution(this, Reference(
				name = "portRef",
				referenceId = portRef.verticeId,
				additionalInfo = portRef,
				resolveAfter = listOf(portRef.verticeId)
			))
		}
		if (reader.hasAttribute("brokenRefDesignError")) {
			brokenRefDesignError = Net.BROKEN_REF_DESIGN_ERROR
		}
	}

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		super.resolve(reference, referenceResolver)
		if (reference.name == "portRef") {
			val vertice: Vertice? = referenceResolver.getStorable(reference.referenceId)

			val portId = (reference.additionalInfo as PortRef).portId

			if (vertice == null) {
				LOG.warn("Couldn't resolve Vertice ${reference.referenceId} to connect to Net")
				brokenRefDesignError = Net.BROKEN_REF_DESIGN_ERROR
				BaseModule.eventBus.post(SystemMalfunctionEvent("Broken port reference: verticeID=${reference.referenceId}, portId=$portId"))
				return
			}
			try {
				val port = vertice.getPort<T>(portId)
				_ports.add(port)
				if (port is OutputPort<*> && port.weakBehaviour != null) {
					weakOutputPortCount++
				}
				weakOwnerCacheValid = false
				port.connectTo(this)
			} catch (_: NoSuchElementException) {
				// If vertice has a DesignError, we assume that it is a SubGraphVerticeRef with a broken reference,
				// and we can't connect this Net that Vertice. Its wires keep the connection, see UnresolvedPortSource.
				// A pin that its circuit lost is dropped: its ID may be given to a new pin.
				if (vertice.designError == null) {
					LOG.warn("Couldn't resolve Port $portId of Vertice ${System.getClassName(vertice)}")
					brokenRefDesignError = Net.BROKEN_REF_DESIGN_ERROR
					BaseModule.eventBus.post(IssueImpl(
						severity = IssueSeverity.Error,
						name = Translations.getString("graph.designError.brokenPortRef.text"),
						description = Translations.getString("graph.designError.brokenPortRef.desc", portId, vertice.type),
						origin = Translations.getString("graph.element.net.name"),
						context = Translations.getString("graph.action.load.name")))
				}
			}
		}
	}

	/** ---- [NetImpl] */

	/** Reports the connections of a [Net] to ports that don't exist (yet), see [unresolvedPortSources]. */
	fun interface UnresolvedPortSource {
		fun unresolvedPortsOf(net: Net<*>): List<PortRef>
	}

	/** Used for storing references to the [Port]s of a [Net]: the port [portId] of [owner].*/
	class PortRef(val owner: Vertice? = null, var portId: Int = -1) : AbstractStorable() {

		var verticeId: Int = -1

		override fun write(writer: StoreWriter) {
			writer.writeInt("verticeId", writer.provideIdentity(owner!!))
			writer.writeInt("portId", portId)
		}

		override fun read(reader: StoreReader) {
			verticeId = reader.readInt("verticeId")
			portId = reader.readInt("portId")
		}

		override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
			// empty
		}
	}

	private inner class PortPropertyListener : PropertyChangeListener<Any> {
		override fun propertyChanged(e: PropertyChangeEvent<Any>) {
			stateChanged()
		}
	}
}