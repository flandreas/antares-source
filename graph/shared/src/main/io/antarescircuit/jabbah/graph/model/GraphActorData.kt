package io.antarescircuit.jabbah.graph.model

import io.antarescircuit.jabbah.execution.actor.ActorData

/**
 * An [ActorData] used for graph related actors that remembers the [Port] that has changed.
 */
interface GraphActorData : ActorData {

	/**
	 * Returns the [Port] whose signal change triggered the scheduling of a [Vertice]. Can be `null`
	 * if the change wasn't triggered by a [Port] (for example in case of a switch that has no input),
	 * or if the [Vertice] is executed at simulation startup.
	 */
	val changedPort: Port<*>?

	/** Determines whether the signal change occurred on an input.*/
	val isInput: Boolean

	/**
	 * The [OutputPort] that sends this [GraphActorData] into a [Graph]. Usually the same as [changedPort],
	 * but might be different if the originating [changedPort] lies behind a [SubGraphPort]. UI related
	 * classes will use [immediatePort] to find UI representations of objects to which this [immediatePort] belongs.
	 */
	val immediatePort: Port<*>?

	val force: Boolean

	/** Returns a [Port]'s signal, sampled on arrival or read live according to the implementation. */
	fun <T : Any> getSignal(portId: Int): T?

	/** Returns `true` if [later] reports a change of the same [Port] and keeps [force]. */
	fun isChangeOfSamePort(later: ActorData): Boolean =
		later is GraphActorData && later.changedPort === changedPort && (later.force || !force)
}

/** Captures all inputs together when a scripted or edge-triggered component receives an input event requiring sampling. */
class SampledGraphActorData private constructor(
	override val changedPort: InputPort<*>,
	override val force: Boolean,
	private val directSignals: Array<Any?>?,
	private val sparsePortIds: IntArray?,
	private val sparseSignals: Array<Any?>?
) : GraphActorData {

	constructor(
		changedPort: InputPort<*>,
		inputs: List<InputPort<*>>,
		force: Boolean = false
	) : this(changedPort, force, buildDirectOrNull(inputs), null, null) {
		if (directSignals == null) {
			val ids = IntArray(inputs.size)
			val vals = arrayOfNulls<Any?>(inputs.size)
			for (i in 0 until inputs.size) {
				val input = inputs[i]
				ids[i] = input.portId
				vals[i] = input.getIncomingSignal()
			}
			lazySparseIds = ids
			lazySparseVals = vals
		}
	}

	companion object {
		private const val MAX_DIRECT_PORT_ID = 64

		private fun buildDirectOrNull(inputs: List<InputPort<*>>): Array<Any?>? {
			var maxId = 0
			for (i in 0 until inputs.size) {
				val id = inputs[i].portId
				if (id < 0 || id > MAX_DIRECT_PORT_ID) return null
				if (id > maxId) maxId = id
			}
			val arr = arrayOfNulls<Any?>(maxId + 1)
			for (i in 0 until inputs.size) {
				val input = inputs[i]
				arr[input.portId] = input.getIncomingSignal()
			}
			return arr
		}

		/** Captures all input ports from [ports] without allocating an intermediate filtered list. */
		fun fromPorts(changedPort: InputPort<*>, ports: List<Port<*>>, force: Boolean = false): SampledGraphActorData {
			var maxId = 0
			var inputCount = 0
			var directOk = true
			for (i in 0 until ports.size) {
				val p = ports[i]
				if (p.portType.isInput) {
					inputCount++
					val id = p.portId
					if (id < 0 || id > MAX_DIRECT_PORT_ID) {
						directOk = false
					} else if (id > maxId) {
						maxId = id
					}
				}
			}
			if (directOk) {
				val arr = arrayOfNulls<Any?>(maxId + 1)
				for (i in 0 until ports.size) {
					val p = ports[i]
					if (p.portType.isInput) {
						arr[p.portId] = (p as InputPort<*>).getIncomingSignal()
					}
				}
				return SampledGraphActorData(changedPort, force, arr, null, null)
			}
			val ids = IntArray(inputCount)
			val vals = arrayOfNulls<Any?>(inputCount)
			var idx = 0
			for (i in 0 until ports.size) {
				val p = ports[i]
				if (p.portType.isInput) {
					ids[idx] = p.portId
					vals[idx] = (p as InputPort<*>).getIncomingSignal()
					idx++
				}
			}
			return SampledGraphActorData(changedPort, force, null, ids, vals)
		}
	}

	private val fallbackSparseIds: IntArray? = sparsePortIds
	private val fallbackSparseValues: Array<Any?>? = sparseSignals

	private var lazySparseIds: IntArray? = null
	private var lazySparseVals: Array<Any?>? = null

	override val isInput: Boolean get() = true
	override val immediatePort: Port<*> get() = changedPort

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getSignal(portId: Int): T? {
		val direct = directSignals
		if (direct != null) {
			return if (portId >= 0 && portId < direct.size) direct[portId] as T? else null
		}
		val ids = fallbackSparseIds ?: lazySparseIds ?: return null
		val vals = fallbackSparseValues ?: lazySparseVals ?: return null
		for (i in 0 until ids.size) {
			if (ids[i] == portId) return vals[i] as T?
		}
		return null
	}

	override fun dataToString(): String {
		val sb = StringBuilder("{")
		val direct = directSignals
		if (direct != null) {
			var first = true
			for (i in 0 until direct.size) {
				val v = direct[i]
				if (v != null) {
					if (!first) sb.append(", ")
					sb.append(i).append('=').append(v)
					first = false
				}
			}
		} else {
			val ids = fallbackSparseIds ?: lazySparseIds
			val vals = fallbackSparseValues ?: lazySparseVals
			if (ids != null && vals != null) {
				for (i in 0 until ids.size) {
					if (i > 0) sb.append(", ")
					sb.append(ids[i]).append('=').append(vals[i])
				}
			}
		}
		sb.append('}')
		return sb.toString()
	}

	/** A sample of other inputs must not be replaced, since it may be a clock edge that would be lost. */
	override fun isReplaceableBy(later: ActorData): Boolean = isChangeOfSamePort(later)
}

/** A [GraphActorData] implementation that stores the single [Port] signal.*/
class StoringGraphActorData(
	override val changedPort: Port<*>?,
	val signal: Any?,
	override val isInput: Boolean = true,
	override val immediatePort: Port<*>? = changedPort,
	override val force: Boolean = false
) : GraphActorData {

	override fun dataToString(): String = "${changedPort?.name}:$signal"

	@Suppress("UNCHECKED_CAST")
	override fun <T : Any> getSignal(portId: Int): T? = signal as T?
}
