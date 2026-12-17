package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphExecutionContext
import io.antarescircuit.jabbah.graph.model.OutputPort
import io.antarescircuit.jabbah.graph.model.net.CombinedNetAccess

/**
 * A [CombinedNetAccess] that can access subword of [DigitalSignal]s. Needed as a consequence of bus splitting.
 */
class DigitalCombinedNetAccess(
	port: OutputPort<DigitalSignal>,
	val width: BitWidth,
	val index: Int
) : CombinedNetAccess<DigitalSignal>(port) {

	override val assertedSignal: DigitalSignal?
		get() {
			val outgoing = port.getOutgoingSignal() ?: return null
			return if (index == 0 && width.width == outgoing.bitWidth.width) {
				outgoing
			} else {
				outgoing.getSubword(width, index)
			}
		}

	override fun isConsistentWith(signal: DigitalSignal?, signalHandler: SignalHandler): Boolean {
		val outgoing = port.getOutgoingSignal()
		if (outgoing == null || outgoing.isFullyUndefined) {
			return true
		}
		val ctx = signalHandler.executionContext
		if (ctx is GraphExecutionContext<*>) {
			val asserted = if (index == 0 && width.width == outgoing.bitWidth.width) {
				outgoing
			} else {
				outgoing.getSubword(width, index)
			}
			@Suppress("UNCHECKED_CAST")
			return (ctx as GraphExecutionContext<DigitalSignal>)
				.netSignalApplier.signalsAreConsistent(asserted, signal)
		}
		return false
	}

	override fun isSignalFullyUndefined(signal: DigitalSignal?): Boolean = signal == null || signal.isFullyUndefined

	override val isFullyUndefined: Boolean get() {
		val outgoing = port.getOutgoingSignal() ?: return true
		if (outgoing.isFullyUndefined) return true
		if (!outgoing.isPartiallyUndefined) return false
		return if (index == 0 && width.width == outgoing.bitWidth.width) {
			outgoing.isFullyUndefined
		} else {
			outgoing.getSubword(width, index).isFullyUndefined
		}
	}

	override val isPartiallyUndefined: Boolean get() {
		val outgoing = port.getOutgoingSignal() ?: return true
		if (!outgoing.isPartiallyUndefined) return false
		return if (index == 0 && width.width == outgoing.bitWidth.width) {
			true
		} else {
			outgoing.getSubword(width, index).isPartiallyUndefined
		}
	}

	override fun replaceUndefinedFrom(origin: DigitalSignal?, replacement: DigitalSignal?, signalHandler: SignalHandler): DigitalSignal? {
		var signal = origin
		if (replacement != null) {
			signal = origin?.defineSubword(replacement, index)
				?: DigitalSignalFactory.undefined((port as DigitalPort).bitWidth).defineSubword(replacement, index)
			port.owner?.replaceUndefinedOutput(signal)
		}
		return signal
	}

	override fun withOutputPort(newPort: OutputPort<DigitalSignal>): DigitalCombinedNetAccess =
		DigitalCombinedNetAccess(newPort, width, index)

	fun contains(other: DigitalCombinedNetAccess): Boolean {
		return index * width.width <= other.index * other.width.width
			&& (index + 1) * width.width >= (other.index + 1) * other.width.width
	}

	override fun equals(other: Any?): Boolean {
		if (this === other) return true
		if (other == null || this::class != other::class) return false

		other as DigitalCombinedNetAccess

		if (width != other.width) return false
		if (index != other.index) return false
		if (port !== other.port) return false

		return true
	}

	override fun hashCode(): Int {
		var result = port.hashCode()
		result = 31 * result + width.hashCode()
		result = 31 * result + index
		return result
	}
}