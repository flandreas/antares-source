package io.antarescircuit.jabbah.graph.model.port

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.event.PropertyChangeListener
import io.antarescircuit.jabbah.base.event.PropertyChangeSupport
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Describable
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.edit.model.text.description.observableDescription
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.Port.Companion.PROP_DESC
import io.antarescircuit.jabbah.graph.model.Port.Companion.PROP_NAME
import io.antarescircuit.jabbah.graph.model.Port.Companion.PROP_PORT_TYPE
import io.antarescircuit.jabbah.graph.model.net.*
import io.antarescircuit.jabbah.graph.model.vertice.AbstractVertice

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
					val ownAccess = combinedNet.accessOf(this)
					if (ownAccess != null) {
						_combinedNets.add(combinedNet)
						_ownAccesses.add(ownAccess)
						if (combinedNet.netTopologyChanger.isNotEmpty()) {
							combinedNet.netTopologyChanger.forEach { it.addNetTopologyChangeListener(this) }
						}
					}
				}
		}
	}

	private fun clearCombinedNets() {
		_combinedNets.forEach { combinedNet ->
			combinedNet.netTopologyChanger.forEach { it.removeNetTopologyChangeListener(this) }
		}
		_combinedNets.clear()
		_ownAccesses.clear()
	}

	/** ---- [InputPort] interface */

	override var unconnectedStartValue: T? = null

	override var isOptional: Boolean = false

	protected var _incomingSignal: T? = null

	private var incomingSignalRevoked: Boolean = false

	override fun getIncomingSignal(): T? {
		return _incomingSignal ?: getDefaultSignal()
	}

	override fun setIncomingSignal(signal: T?, signalHandler: SignalHandler, force: Boolean) {
		isOutputDominant = false
		if (force || differingInput(signal) || incomingSignalRevoked && portType == PortType.INOUT) {
			storeIncomingSignal(signal)
			val o = owner
			if (o is AbstractVertice) {
				o.inputChanged(this, signalHandler, force)
			} else {
				o?.inputChanged(this, signalHandler, force)
			}
		} else if (if (signalHandler is SchedulerImpl) signalHandler.isLogTrace else signalHandler.isLogTrace) {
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

	private val _combinedNets = mutableListOf<CombinedNet<T>>()

	/** Parallel to [_combinedNets]: cached `combinedNet.accessOf(this)` from [formNet]. */
	private val _ownAccesses = mutableListOf<CombinedNetAccess<T>>()

	override val combinedNets: List<CombinedNet<T>> get() = _combinedNets

	internal fun ownAccessAt(index: Int): CombinedNetAccess<T> = _ownAccesses[index]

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
		val currentNet = net ?: return

		val combinedCount = _combinedNets.size
		if (combinedCount > 0) {
			var anyConflict = false
			// Tuning: An index loop with cached own accesses avoids iterator allocations and linear scans
			for (i in 0 until combinedCount) {
				val combinedNet = _combinedNets[i]
				val ownAccess = _ownAccesses[i]
				if (combinedNet.checkAllForConflict(ownAccess, signalHandler) != null) {
					// Try to withdraw all weak signal in the net that might be the cause of inconsistency
					withdrawWeakSignals(combinedNet, ownAccess, signalHandler)

					combinedNet.checkAllForConflict(ownAccess, signalHandler)?.let { conflict ->
						anyConflict = true
						raiseInconsistentNetError(conflict, signalHandler)
					}
				}
			}

			if (anyConflict) {
				return
			}
		}

		// All CombinedNets are consistent
		val netImpl = currentNet as? NetImpl<T>
		val netError = if (netImpl != null) netImpl.executionError else currentNet.executionError
		if (netError == null) {
			if (combinedCount == 0 || !isOutputPartiallyUndefined) {
				val ctx = if (signalHandler is SchedulerImpl) signalHandler.executionContext else signalHandler.executionContext
				val applier = (ctx as? GraphExecutionContext<*>)?.netSignalApplier
				if (applier == null || (if (applier is DefaultNetSignalApplier<*>) applier.onlyReplacesUndefinedOnCombinedNets else applier.onlyReplacesUndefinedOnCombinedNets)) {
					if (netImpl != null) {
						netImpl.setSignal(_outgoingSignal, this, this, signalHandler, force)
					} else {
						currentNet.setSignal(_outgoingSignal, this, this, signalHandler, force)
					}
					return
				}
			}
			val replacement = replaceOwnUndefinedSignals(signalHandler)
			if (netImpl != null) {
				netImpl.setSignal(replacement.signal, replacement.originPort, this, signalHandler, force)
			} else {
				currentNet.setSignal(replacement.signal, replacement.originPort, this, signalHandler, force)
			}
			return
		}

		// Net has become consistent and has to recover from execution error
		if (!isOutputFullyUndefined) {
			signalHandler.logTrace(System.getClass(this), portId) { "recover net by forwarding defined signal $_outgoingSignal into net '${currentNet.id}'" }
			resetExecutionError()
			if (netImpl != null) {
				netImpl.setSignal(_outgoingSignal, this, this, signalHandler, force)
			} else {
				currentNet.setSignal(_outgoingSignal, this, this, signalHandler, force)
			}
			return
		}

		// Net has become consistent by withdrawing an inconsistent signal and asserting a fully undefined signal
		// Check if there is a Port that asserts a defined signal to the net, and let it re-assert its signal
		val replacement = replaceOwnUndefinedSignals(signalHandler)
		resetExecutionError()

		if (netImpl != null) {
			netImpl.setSignal(replacement.signal, replacement.originPort, this, signalHandler, force)
		} else {
			currentNet.setSignal(replacement.signal, replacement.originPort, this, signalHandler, force)
		}
	}

	private fun withdrawWeakSignals(combinedNet: CombinedNet<T>, ownAccess: CombinedNetAccess<T>, signalHandler: SignalHandler) {
		val signal = ownAccess.assertedSignal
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
