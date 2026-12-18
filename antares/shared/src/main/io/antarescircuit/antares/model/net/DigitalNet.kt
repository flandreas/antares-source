package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.*
import io.antarescircuit.antares.model.vertice.AdjustableBitWidth
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.net.NetImpl

/**
 * Extends [NetImpl] to add the following responsibilities:
 * - convert `null` signals to [Bit.False]
 * - identify and propagate a design error if this [Net] connects [Port]s with incompatible [BitWidth]
 */
open class DigitalNet : NetImpl<DigitalSignal>() {

	companion object {
		private val LOG by logger(DigitalNet::class)
	}

	private var bitWidthCompatibilityError: DesignError? = null

	/** ---- [NetImpl] */

	override val signal: DigitalSignal?
		get() = super.signal ?: DigitalSignalFactory.allOf(bitWidth, Bit.Undefined)

	override var signalBuffer: DigitalSignal?
		get() = super.signalBuffer ?: DigitalSignalFactory.allOf(bitWidth, Bit.Undefined)
		set(value) {
			super.signalBuffer = value
		}

	override fun cloneEmpty(): Net<DigitalSignal> = DigitalNet()

	/** ---- [GraphElement] */

	override val designError: DesignError?
		get() = super.designError ?: bitWidthCompatibilityError

	/** ---- [Net] */

	override val signalDescription: String? get() {
		if (signal == null) {
			return ""
		}
		return if (ports.size >= 1) {
			CurrentDigitalSignalNotation.notation.notate(signal!!, (ports.first() as DigitalPort).signalRepresentation)
		} else {
			CurrentDigitalSignalNotation.notation.notate(signal!!, DigitalSignalRepresentation.HEXADECIMAL)
		}
	}

	override fun setSignal(signal: DigitalSignal?, origin: OutputPort<DigitalSignal>, immediatePort: OutputPort<DigitalSignal>, signalHandler: SignalHandler, force: Boolean) {
		if (signal?.hasError == true) {
			raiseError(signal, origin, signalHandler)
		} else {
			super.setSignal(signal, origin, immediatePort, signalHandler, force)
		}
	}

	private fun raiseError(signal: DigitalSignal, origin: OutputPort<DigitalSignal>, signalHandler: SignalHandler) {
		val error = SignalError(origin, signalHandler.executionTime)
		val logMsg = "Error signal $signal from port ${origin.portId} in ${origin.owner?.id}"
		LOG.trace(logMsg)
		executionError = error
		signalHandler.deferExecutionError(error)
	}

	/** ---- [DigitalNet] */

	val bitWidth: BitWidth
		get() = (firstPortOrNull() as DigitalPort?)?.bitWidth ?: BitWidth.BW_1

	fun establishedBitWidthBesidesPort(port: DigitalPort): BitWidth? {
		if (portsCount == 0) {
			return null
		}
		return (ports.firstOrNull { it !== port } as DigitalPort?)?.bitWidth
	}

	fun youngestAdjustablePortBesides(port: DigitalPort): DigitalPort? {
		return ports
			.filter { it !== port && it.owner is AdjustableBitWidth }
			.maxByOrNull { it.owner!!.id } as DigitalPort?
	}

	/** The ports of the net by bit width, if their bit widths are inconsistent (see [checkBitWidthCompatibility]). */
	val inconsistentBitWidthPorts: Map<Int, List<DigitalPort>>
		get() = if (bitWidthCompatibilityError == null) emptyMap() else fixedWidthPorts().groupBy { it.bitWidth.width }

	private fun fixedWidthPorts(): List<DigitalPort> = ports.map { it as DigitalPort }.filter { !it.isAdaptive }

    private fun getOccurringBitWidths(): Set<Int> = fixedWidthPorts().map { it.bitWidth.width }.toSet()

	fun checkBitWidthCompatibility() {
		val occurringBitWidths = getOccurringBitWidths()
		bitWidthCompatibilityError = if (occurringBitWidths.size > 1) {
			val bitWidthNames = occurringBitWidths.map { it.toString() }.toSet()
			DesignError(Translations.getString("digitalnet.designError.text", bitWidthNames.joinToString(separator = ",")))
		} else {
			null
		}
	}
}