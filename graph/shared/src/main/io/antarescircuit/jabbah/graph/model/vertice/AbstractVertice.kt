package io.antarescircuit.jabbah.graph.model.vertice

import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.element.AbstractGraphElement
import io.antarescircuit.jabbah.graph.model.net.NetCombiner
import io.antarescircuit.jabbah.graph.model.port.PortImpl
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

/**
 * An abstract base implementation of the [Vertice] interface.
 */
abstract class AbstractVertice(
	name: String? = null
) : AbstractGraphElement(), Vertice {

	/** Contains all [Port]s of this [Vertice].*/
	private val ports = mutableListOf<Port<*>>()

	/** Caches property [inputCount] during simulation for faster, very often used access. */
	private var cachedInputCount: Int = 0

	/** Reusable immutable actor data for `force == false` to avoid per-event allocations. */
	private var cachedNullActorData: ActualPortValueActorData? = null
	private var cachedPortActorData: Array<ActualPortValueActorData?>? = null

	/** ---- [Vertice] interface */

	override var name: String? = name
		set(value) {
			if (value != field) {
				field = value
				stateChanged()
			}
		}

	override val portsCount: Int get() = ports.size

	override val inputCount: Int get() {
		if (executionRunning) return cachedInputCount
		var count = 0
		for (i in 0 until ports.size) {
			if (ports[i].portType.isInput) count++
		}
		return count
	}

	override val outputCount: Int get() {
		var count = 0
		for (i in 0 until ports.size) {
			if (ports[i].portType.isOutput) count++
		}
		return count
	}

	override val isConnected: Boolean get() {
		for (i in 0 until ports.size) {
			if (ports[i].isConnected) return true
		}
		return false
	}

	override val isFullyConnected: Boolean get() {
		for (i in 0 until ports.size) {
			if (!ports[i].isConnected) return false
		}
		return true
	}

	override val hasAnyOutput: Boolean get() {
		for (i in 0 until ports.size) {
			if (ports[i].portType.isOutput) return true
		}
		return false
	}

	override val hasUnconnectedInput: Boolean get() {
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isInput && !p.isConnected) return true
		}
		return false
	}

	override fun inputChanged(input: InputPort<*>, signalHandler: SignalHandler, force: Boolean) {
		val pd = propagationDelay
		val delay = if (pd is LongValueImpl) pd.value else pd.value
		if (if (signalHandler is SchedulerImpl) signalHandler.isLogTrace else signalHandler.isLogTrace) {
			signalHandler.logActorTrace(this) { "input changed to ${dataToString()}, will calculate at ${signalHandler.executionTime + delay} ns" }
		}

		requestActingAfter(signalHandler, delay, createActorData(input, force))
		stateChanged(signalHandler, Vertice.STATE_CHANGE_INPUT)
	}

	override fun outputChanged(output: OutputPort<*>, signalHandler: SignalHandler) {
		stateChanged(signalHandler, Vertice.STATE_CHANGE_OUTPUT)
	}

	override fun <T : Any> addPort(port: Port<T>) {
		addPort(port, freePortId)
	}

	private val freePortId: Int get() {
		// For efficiency reasons don't try to find holes in the sequence
		return (ports.map { it.portId }.maxOrNull() ?: 0) + 1
	}

	override fun removePort(port: Port<*>) {
		port.owner = null
		port.net?.unconnect(port)
		ports.remove(port)
		cachedPortActorData = null
	}

	override fun removeLastPorts(index: Int) {
		var i = ports.size - 1
		while (i >= index) {
			removePort(ports[i])
			i--
		}
	}

	override fun <T : Any> getPort(): Port<T> {
		@Suppress("UNCHECKED_CAST")
		return ports[0] as Port<T>
	}

	override fun hasPort(name: String?): Boolean {
		if (name == null) return false
		for (i in 0 until ports.size) {
			if (ports[i].name == name) return true
		}
		return false
	}

	override fun hasPort(id: Int): Boolean {
		val idx = id - 1
		if (idx >= 0 && idx < ports.size && ports[idx].portId == id) return true
		for (i in 0 until ports.size) {
			if (ports[i].portId == id) return true
		}
		return false
	}

	override fun getPorts(): List<Port<*>> = ports

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getPort(name: String): Port<T> {
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.name == name) return p as Port<T>
		}
		throw NoSuchElementException("Port with name '$name' not found")
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getPort(id: Int): Port<T> {
		val idx = id - 1
		if (idx >= 0 && idx < ports.size) {
			val p = ports[idx]
			if (p.portId == id) return p as Port<T>
		}
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portId == id) return p as Port<T>
		}
		throw NoSuchElementException("Port with id $id not found")
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getPortAtIndex(index: Int): Port<T> =
		ports[index] as Port<T>

	override fun hasInput(name: String?): Boolean {
		if (name == null) return false
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isInput && p.name == name) return true
		}
		return false
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getInput(): InputPort<T> {
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isInput) return p as InputPort<T>
		}
		throw NoSuchElementException("No input port found")
	}

	override fun getInputs(): List<InputPort<*>> {
		val result = ArrayList<InputPort<*>>(ports.size)
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isInput) result.add(p as InputPort<*>)
		}
		return result
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getInput(name: String): InputPort<T> {
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isInput && p.name == name) return p as InputPort<T>
		}
		throw NoSuchElementException("Input port with name '$name' not found")
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getInput(id: Int): InputPort<T> {
		val idx = id - 1
		if (idx >= 0 && idx < ports.size) {
			val p = ports[idx]
			if (p.portId == id && p.portType.isInput) return p as InputPort<T>
		}
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isInput && p.portId == id) return p as InputPort<T>
		}
		throw NoSuchElementException("Input port with id $id not found")
	}

	override fun hasOutput(name: String?): Boolean {
		if (name == null) return false
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isOutput && p.name == name) return true
		}
		return false
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getOutput(): OutputPort<T> {
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isOutput) return p as OutputPort<T>
		}
		throw NoSuchElementException("No output port found")
	}

	override fun getOutputs(): List<OutputPort<*>> {
		val result = ArrayList<OutputPort<*>>(ports.size)
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isOutput) result.add(p as OutputPort<*>)
		}
		return result
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T> getTypedOutputs(): List<T> {
		val result = ArrayList<T>(ports.size)
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isOutput) result.add(p as T)
		}
		return result
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getOutput(name: String): OutputPort<T> {
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isOutput && p.name == name) return p as OutputPort<T>
		}
		throw NoSuchElementException("Output port with name '$name' not found")
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getOutput(id: Int): OutputPort<T> {
		val idx = id - 1
		if (idx >= 0 && idx < ports.size) {
			val p = ports[idx]
			if (p.portId == id && p.portType.isOutput) return p as OutputPort<T>
		}
		for (i in 0 until ports.size) {
			val p = ports[i]
			if (p.portType.isOutput && p.portId == id) return p as OutputPort<T>
		}
		throw NoSuchElementException("Output port with id $id not found")
	}

	override fun <T : Any> replaceUndefinedOutput(signal: T?) { }

	override fun <T : Any> notifyResendSignal(port: OutputPort<T>, signalHandler: SignalHandler) { }

	/** ---- [Storable] interface */

	/**
	 * Determines whether this [AbstractVertice] and its subclasses store the [name] property as [Storable].
	 * The default is `true`. Subclasses that translate the [name] property using [TranslatableText] will
	 * return `false` and store the [TranslatableText] instead.
	 */
	protected open val storesName: Boolean get() = true

	override fun write(writer: StoreWriter) {
		super.write(writer)
		if (storesName && name != null) {
			writer.writeString("name", name!!)
		}
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		if (storesName && reader.hasAttribute("name")) {
			name = reader.readString("name")
		}
	}

	/** ---- [Actor] interface */

	override fun executionInitialize(signalHandler: SignalHandler) {
		cachedInputCount = inputCount
		super.executionInitialize(signalHandler)
		ports.forEach { it.executionStarted(signalHandler) }
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		super.executionStopped(signalHandler)
		ports.forEach { it.executionStopped(signalHandler) }
	}

	override fun formNet(signalHandler: SignalHandler) {
		super.formNet(signalHandler)

		if (!(this is NetCombiner && this.isNetCombiner)  || this.requiresCombinedNets(signalHandler)) {
			getOutputs().forEach {
				it.formNet(signalHandler)
			}
		}
	}

	override val isBreakpoint: Boolean get() = super.isBreakpoint && hasAnyOutput

	/** ---- [AbstractVertice] */

	/** Returns `true` when [data] reads live incoming port signals rather than carrying sampled or stored values. */
	protected fun isActualPortValueData(data: ActorData): Boolean = data is ActualPortValueActorData

	/** Extracts [GraphActorData.changedPort] using concrete checks to avoid interface dispatch on Wasm. */
	protected fun extractChangedPort(data: ActorData): Port<*>? = when (data) {
		is ActualPortValueActorData -> data.changedPort
		is StoringGraphActorData -> data.changedPort
		is SampledGraphActorData -> data.changedPort
		else -> (data as GraphActorData).changedPort
	}

	/** Extracts [GraphActorData.force] using concrete checks to avoid interface dispatch on Wasm. */
	protected fun extractForce(data: ActorData): Boolean = when (data) {
		is ActualPortValueActorData -> data.force
		is StoringGraphActorData -> data.force
		is SampledGraphActorData -> data.force
		else -> (data as GraphActorData).force
	}

	/** Visible for testing. */
	open fun createActorData(inputPort: InputPort<*>?, force: Boolean = false, signal: Any? = null): GraphActorData {
		if (!force) {
			if (inputPort == null) {
				return cachedNullActorData ?: ActualPortValueActorData(null, true, force = false).also { cachedNullActorData = it }
			}
			val pid = if (inputPort is PortImpl<*>) inputPort.portId else inputPort.portId
			val idx = pid - 1
			val size = ports.size
			if (idx >= 0 && idx < size && ports[idx] === inputPort) {
				var cache = cachedPortActorData
				if (cache == null || cache.size < size) {
					cache = arrayOfNulls(size)
					cachedPortActorData = cache
				}
				return cache[idx] ?: ActualPortValueActorData(inputPort, true, force = false).also { cache[idx] = it }
			}
		}
		return ActualPortValueActorData(inputPort, true, force = force)
	}

	/**
	 * Clears all [Port]s, i.e. removes them from this [AbstractVertice].
	 * This method should only be called when instantiating [AbstractVertice]s as [Storable]s, which must
	 * use the default constructor of leaf classes and therefore redo the standard [Port] setup in non-default
	 * constructors.
	 */
	protected fun clearPorts() {
		ports.forEach { it.owner = null }
		ports.clear()
		cachedPortActorData = null
	}

	protected fun <T : Any> addPort(port: Port<T>, portId: Int) {
		require(!ports.contains(port)) { "Port already contained" }
		require(!hasPort(port.name)) { "Port with name '${port.name}' already contained" }
		require(ports.none { it.portId == portId }) { "Port with ID $portId already contained" }
		ports.add(port)
		port.portId = portId
		port.owner = this
		cachedPortActorData = null
	}

	private fun dataToString(): String {
		val s = StringBuilder()
		for (input in getInputs()) {
			s.append("${input.portId}: ${input.getIncomingSignal()} ")
		}
		return s.toString()
	}

	/**
	 * A [GraphActorData] implementation that forwards the request for the signal to the corresponding [Port],
	 * hence using the actual [Port] values at this very moment, instead of using values as they were
	 * when this [Vertice] requested calculation.
	 */
	private inner class ActualPortValueActorData(
		override val changedPort: Port<*>?,
		override val isInput: Boolean = true,
		override val immediatePort: Port<*>? = changedPort,
		override val force: Boolean
	) : GraphActorData {

		override fun <T : Any> getSignal(portId: Int): T? =
			getInput<T>(portId).getIncomingSignal()

		override fun dataToString(): String = this@AbstractVertice.dataToString()

		/** A change of another input must not be replaced, since calculators may react to the changed port. */
		override fun isReplaceableBy(later: ActorData): Boolean = isChangeOfSamePort(later)
	}
}