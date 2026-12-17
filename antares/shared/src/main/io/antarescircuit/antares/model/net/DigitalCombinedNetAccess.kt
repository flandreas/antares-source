package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthImpl
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.graph.model.DefaultNetSignalApplier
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

	private val portImpl: DigitalPortImpl? = port as? DigitalPortImpl
	private val widthInt: Int = if (width is BitWidthImpl) width.width else width.width

	override val assertedSignal: DigitalSignal?
		get() {
			val outgoing = portImpl?.fastOutgoingSignal ?: port.getOutgoingSignal() ?: return null
			if (outgoing is DefinedWord) {
				return if (index == 0 && widthInt == outgoing.bitWidthWidth) {
					outgoing
				} else {
					outgoing.getSubword(width, index)
				}
			}
			return if (index == 0 && widthInt == outgoing.bitWidth.width) {
				outgoing
			} else {
				outgoing.getSubword(width, index)
			}
		}

	override fun isConsistentWith(signal: DigitalSignal?, signalHandler: SignalHandler): Boolean {
		val outgoing: DigitalSignal?
		val pImpl = portImpl
		if (pImpl != null) {
			val fast = pImpl.fastOutgoingSignal
			if (fast !is DefinedWord && fast.isFullyUndefined) {
				return true
			}
			outgoing = fast
		} else {
			if (port.isOutputFullyUndefined) {
				return true
			}
			outgoing = port.getOutgoingSignal()
		}
		val ctx = if (signalHandler is SchedulerImpl) signalHandler.executionContext else signalHandler.executionContext
		if (ctx is GraphExecutionContext<*>) {
			val asserted = if (outgoing == null) {
				null
			} else if (outgoing is DefinedWord) {
				if (index == 0 && widthInt == outgoing.bitWidthWidth) outgoing else outgoing.getSubword(width, index)
			} else {
				if (index == 0 && widthInt == outgoing.bitWidth.width) outgoing else outgoing.getSubword(width, index)
			}
			@Suppress("UNCHECKED_CAST")
			val applier = (ctx as GraphExecutionContext<DigitalSignal>).netSignalApplier
			return if (applier is DefaultNetSignalApplier<DigitalSignal>) {
				applier.signalsAreConsistent(asserted, signal)
			} else {
				applier.signalsAreConsistent(asserted, signal)
			}
		}
		return false
	}

	override val isFullyUndefined: Boolean get() {
		val outgoing = portImpl?.fastOutgoingSignal ?: port.getOutgoingSignal() ?: return true
		if (outgoing is DefinedWord) return false
		if (!outgoing.isPartiallyUndefined) return false
		return if (index == 0 && widthInt == outgoing.bitWidth.width) {
			outgoing.isFullyUndefined
		} else {
			outgoing.getSubword(width, index).isFullyUndefined
		}
	}

	override val isPartiallyUndefined: Boolean get() {
		val outgoing = portImpl?.fastOutgoingSignal ?: port.getOutgoingSignal() ?: return true
		if (outgoing is DefinedWord) return false
		if (!outgoing.isPartiallyUndefined) return false
		return if (index == 0 && widthInt == outgoing.bitWidth.width) {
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