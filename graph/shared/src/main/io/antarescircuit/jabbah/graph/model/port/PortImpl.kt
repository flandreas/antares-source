package io.antarescircuit.jabbah.graph.model.port

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.event.PropertyChangeListener
import io.antarescircuit.jabbah.base.event.PropertyChangeSupport
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Describable
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.edit.model.text.description.observableDescription
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.Port.Companion.PROP_DESC
import io.antarescircuit.jabbah.graph.model.Port.Companion.PROP_NAME
import io.antarescircuit.jabbah.graph.model.Port.Companion.PROP_PORT_TYPE
import io.antarescircuit.jabbah.graph.model.net.*

/**
 * A standard [Port] implementation that can act both as an input and as an output.
 * @param T the type of signal handled by this [PortImpl]
 */
open class PortImpl<T : Any>(
	portType: PortType,
	name: String?,
	description: TranslatableText = TranslatableText(),
	override var customCanBeUndefined: Boolean = false,
	override val weakBehaviour: WeakOutputPortBehaviour<T>? = null
) : BidirectionalPort<T>, Describable, NetTopologyChangeListener {

	constructor(portType: PortType) : this(portType, null)

	companion object {

		val LOG by logger(PortImpl::class)

		fun <T : Any> createInput(name: String? = null): PortImpl<T> =
			PortImpl(PortType.INPUT, name)

		fun <T : Any> createOutput(name: String? = null, canBeUndefined: Boolean = false): PortImpl<T> =
			PortImpl(PortType.OUTPUT, name, customCanBeUndefined = canBeUndefined)

		@Suppress("unused")
		fun <T : Any> createInOut(name: String? = null, canBeUndefined: Boolean = false): PortImpl<T> =
			PortImpl(PortType.INOUT, name, customCanBeUndefined = canBeUndefined)
	}

	protected val changeSupport = PropertyChangeSupport<Any>(this)

	override fun toString(): String {
		return "PortImpl ${portType.name} '$name'"
	}

	override var description: Description by observableDescription(Description(description)) {
		changeSupport.fire(PROP_DESC, null, it)
	}

	/** ---- [Port] interface */

	override var portId: Int = 0

	override var portType: PortType = portType
		set(value) {
			if (value == field) {
				return
			}
			val oldValue = field
			field = value
			changeSupport.fire(PROP_PORT_TYPE, oldValue, field)
		}

	override var name: String? = name
		set(value) {
			if (value == field) {
				return
			}
			val effValue = if (StringUtils.isBlank(value)) null else value
			if (owner != null && effValue != null) {
				if (owner!!.requireUniquePortNames && owner!!.hasPort(effValue)) {
					throw IllegalArgumentException(Translations.getString("graph.port.nameAlreadyExists.msg"))
				}
			}
			val oldValue = field
			field = value
			changeSupport.fire(PROP_NAME, oldValue, field)
		}

	override var owner: Vertice? = null

	override var net: Net<T>? = null

	private var _temporarySignal: T? = null

	override val temporarySignal: T? get() = _temporarySignal

	override fun captureTemporarySignal() {
		_temporarySignal = net?.signalBuffer
	}

	override fun resetTemporarySignal() {
		_temporarySignal = null
	}

	override fun accept(visitor: HierarchyVisitor) {
		visitor.visit(this)
	}

	override fun addPropertyChangeListener(l: PropertyChangeListener<Any>) {
		changeSupport.add(l)
	}

	override fun removePropertyChangeListener(l: PropertyChangeListener<Any>) {
		changeSupport.remove(l)
	}

	override fun connectTo(net: Net<T>) {
		check(this.net == null) { "Port $portId of Vertice ${owner?.id ?: "<notSet>" } already connected to other Net ${this.net!!.id}" }
		this.net = net
	}

	override fun disconnect() {
        lastForwardedUndefined = false
		net = null
	}

	override fun executionStarted(signalHandler: SignalHandler) {
		storeIncomingSignal(null)
		storeOutgoingSignal(null)
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		// Reset CombinedNet because the structure might be changed before the next start of execution
		clearCombinedNets()
	}

	override fun formNet(signalHandler: SignalHandler) {
		if (portType.isOutput) {
			clearCombinedNets()
			CombinedNet
				.createFor(this, signalHandler)
				.forEach { combinedNet ->
					if (combinedNet.accessOf(this) != null) {
						_combinedNets.add(combinedNet)
						if (combinedNet.netTopologyChanger.isNotEmpty()) {
							combinedNet.netTopologyChanger.forEach { it.addNetTopologyChangeListener(this) }
						}
					}
				}
		}
	}

	private fun clearCombinedNets() {
        lastForwardedUndefined = false
		_combinedNets.forEach { combinedNet ->
			combinedNet.netTopologyChanger.forEach { it.removeNetTopologyChangeListener(this) }
		}
		_combinedNets.clear()
	}

	/** ---- [InputPort] interface */

	override var unconnectedStartValue: T? = null

	protected var _incomingSignal: T? = null

	private var incomingSignalRevoked: Boolean = false

	override fun getIncomingSignal(): T? {
		return _incomingSignal ?: getDefaultSignal()
	}

	override fun setIncomingSignal(signal: T?, signalHandler: SignalHandler, force: Boolean) {
		isOutputDominant = false
		if (force || differingInput(signal) || incomingSignalRevoked && portType == PortType.INOUT) {
			storeIncomingSignal(signal)
			owner?.inputChanged(this, signalHandler, force)
		} else if (signalHandler.isLogTrace) {
			// Guarded: the capturing lambda would otherwise be allocated for every unchanged signal
			signalHandler.logActorTrace(owner!!) { "Ignoring incoming signal $signal, already present"}
		}
	}

	protected open fun differingInput(signal: T?): Boolean =
		SignalUtil.differ(signal, _incomingSignal)

	override fun revokeSignal() {
		incomingSignalRevoked = true
	}

	override fun applyUnconnectedStartValue(signalHandler: SignalHandler) {
		setIncomingSignal(unconnectedStartValue, signalHandler)
	}

	/** ---- [OutputPort] interface */

	protected var _outgoingSignal: T? = null

    // Buffered writes and the initial default are not necessarily what we last sent to the net.
    private var lastForwardedUndefined = false

	private val _combinedNets = mutableListOf<CombinedNet<T>>()

	override val combinedNets: List<CombinedNet<T>> get() = _combinedNets

	override fun getOutgoingSignal(): T? {
		return _outgoingSignal ?: getDefaultSignal()
	}

	override val isOutputFullyUndefined: Boolean
		get() = _outgoingSignal == null

	override val isOutputPartiallyUndefined: Boolean
		get() = _outgoingSignal == null

	override fun createAccess(): CombinedNetAccess<T> =
		CombinedNetAccess(this)

	override fun isOutgoingSignalConsistentWith(signal: T?): Boolean =
		isOutputFullyUndefined || SignalUtil.equals(_outgoingSignal, signal)

	override fun setOutgoingSignalBuffered(signal: T?, signalHandler: SignalHandler) {
		isOutputDominant = true
		storeOutgoingSignal(signal)
	}

	override fun setOutgoingSignal(signal: T?, signalHandler: SignalHandler) {
		isOutputDominant = true
		storeOutgoingSignal(signal)
		forwardSignal(signalHandler, force = false)
	}

	override fun flush(signalHandler: SignalHandler, force: Boolean) {
		forwardSignal(signalHandler, force)
	}

	fun syncIncomingSignalWithNegotiatedOutgoingSignal() {
		// Don't synchronize with Net signal, as that one is not available before the
		// next simulation cycle
		storeIncomingSignal(_outgoingSignal)
	}

	/** ---- [BidirectionalPort] */

	override var isOutputDominant: Boolean = true

	override val dominantSignal: T
		get() {
			return if (isOutputDominant) {
				getOutgoingSignal()!!
			} else {
				getIncomingSignal()!!
			}
		}

	/** ---- [NetTopologyChangeListener] */

	override fun handle(event: NetTopologyChangeEvent) {
		formNet(event.signalHandler)
	}

	override fun resendSignal(signalHandler: SignalHandler) {
		owner?.notifyResendSignal(this, signalHandler)
		flush(signalHandler, force = true)
	}

	/** ---- [PortImpl] */

	/**
	 * Returns the default signal value to be used as input or output value if they are `null`.
	 * Returns `null` by default. Can be overwritten by subclasses if they can define more meaningful defaults.
	 */
	protected open fun getDefaultSignal(): T? = null

	protected fun storeIncomingSignal(signal: T?) {
		_incomingSignal = signal
		incomingSignalRevoked = false
	}

	protected fun storeOutgoingSignal(signal: T?) {
		_outgoingSignal = signal
	}

	protected fun clear() {
		storeIncomingSignal(null)
		storeOutgoingSignal(null)
	}

	private fun raiseInconsistentNetError(
		conflict: SignalConflict<T>,
		signalHandler: SignalHandler
	) {

		val error = InconsistentNetError(this, conflict, signalHandler.executionTime)

		val logMsg = "Inconsistent net signal ${conflict.signal} from port $portId in ${owner?.id}. Conflict with " +
			"${conflict.destinationPort.getOutgoingSignal()} from ${conflict.destinationPort.portId} " +
			"in ${conflict.destinationPort.owner!!.id}"
		LOG.trace(logMsg)
		signalHandler.logTrace(System.getClass(this), portId) { logMsg }

		conflict.combinedNet.setExecutionError(error)

		signalHandler.deferExecutionError(error)
	}

	private fun resetExecutionError() {
		combinedNets.forEach {
			it.setExecutionError(null)
			// The nets may have retained different values during the conflict. Let bidirectional
			// boundaries forward the recovered signal even if it matches their previous input.
			it.revokeSignal()
		}
		net!!.executionError = null
	}

	private fun forwardSignal(signalHandler: SignalHandler, force: Boolean) {
		if (net == null) {
			return
		}

        // Repeating a release revokes INOUT inputs even when the resolved net value is unchanged.
        // Bidirectional and weak ports may need to renegotiate their role on each flush.
        if (portType == PortType.OUTPUT && canBeUndefined && weakBehaviour == null) {
            val released = isOutputFullyUndefined
            if (released && lastForwardedUndefined && !force && net!!.executionError == null) {
                return
            }
            lastForwardedUndefined = released
        }

		var anyConflict = false
		// Tuning: An index loop avoids allocating an iterator for every forwarded signal
		for (i in 0 until _combinedNets.size) {
			val combinedNet = _combinedNets[i]
			if (combinedNet.checkAllForConflict(this, signalHandler) != null) {
				// Try to withdraw all weak signal in the net that might be the cause of inconsistency
				withdrawWeakSignals(combinedNet, signalHandler)

				combinedNet.checkAllForConflict(this, signalHandler)?.let { conflict ->
					anyConflict = true
					raiseInconsistentNetError(conflict, signalHandler)
				}
			}
		}

		if (anyConflict) {
            lastForwardedUndefined = false
			return
		}

		// All CombinedNets are consistent
		if (net!!.executionError == null) {
 			val replacement = replaceOwnUndefinedSignals(signalHandler)
			assertSignalToNet(replacement.signal, replacement.originPort, signalHandler, force)
			return
		}

		// Net has become consistent and has to recover from execution error
		if (!isOutputFullyUndefined) {
			signalHandler.logTrace(System.getClass(this), portId) { "recover net by forwarding defined signal $_outgoingSignal into net '${net!!.id}'" }
			resetExecutionError()
			assertSignalToNet(_outgoingSignal, this, signalHandler, force)
			return
		}

		// Net has become consistent by withdrawing an inconsistent signal and asserting a fully undefined signal
		// Check if there is a Port that asserts a defined signal to the net, and let it re-assert its signal
		val replacement = replaceOwnUndefinedSignals(signalHandler)
		resetExecutionError()

		assertSignalToNet(replacement.signal, replacement.originPort, signalHandler, force)
	}

	private fun assertSignalToNet(signal: T?, originPort: OutputPort<T>, signalHandler: SignalHandler, force: Boolean) {
		net!!.setSignal(signal, originPort, this, signalHandler, force)
	}

	private fun withdrawWeakSignals(combinedNet: CombinedNet<T>, signalHandler: SignalHandler) {
		val signal = combinedNet.accessOf(this)!!.assertedSignal
		combinedNet.nets.forEach { net ->
			net.weakOutputPorts.forEach { port ->
				port.weakBehaviour!!.withdrawWeakOutput(signal, port, signalHandler)
			}
		}
	}

	private fun replaceOwnUndefinedSignals(signalHandler: SignalHandler): SignalReplacement<T> =
		if (signalHandler.executionContext is GraphExecutionContext<*>) {
			@Suppress("UNCHECKED_CAST")
			(signalHandler.executionContext as GraphExecutionContext<T>).netSignalApplier
				.replaceOwnUndefinedSignals(this, _outgoingSignal, signalHandler)
		} else {
			SignalReplacement(_outgoingSignal, this)
		}
}
