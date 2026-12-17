package io.antarescircuit.antares.model.port

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.OutputAnnotation
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.net.DigitalCombinedNetAccess
import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.model.port.DigitalPort.Companion.PROP_BIT_WIDTH
import io.antarescircuit.antares.model.port.DigitalPort.Companion.PROP_LOGIC
import io.antarescircuit.antares.model.port.DigitalPort.Companion.PROP_OUTPUT_ANNOTATION
import io.antarescircuit.antares.model.port.DigitalPort.Companion.PROP_SIGNAL_REPRESENTATION
import io.antarescircuit.antares.model.port.DigitalPort.Companion.PROP_TRIGGER
import io.antarescircuit.antares.model.signal.*
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.net.CombinedNetAccess
import io.antarescircuit.jabbah.graph.model.port.PortImpl

/**
 * A standard implementation of the [DigitalPort] interface.
 */
open class DigitalPortImpl(
	portType: PortType,
	name: String? = null,
	logic: Logic = Logic.POSITIVE,
	trigger: Trigger = Trigger.LEVEL,
	bitWidth: BitWidth = BitWidth.BW_1,
	signalRepresentation: DigitalSignalRepresentation? = null,
	description: TranslatableText = TranslatableText(),
	canBeUndefined: Boolean = portType == PortType.INOUT,
	weakBehaviour: WeakOutputPortBehaviour<DigitalSignal>? = null,
	defaultBit: Bit? = null
) : PortImpl<DigitalSignal>(portType, name, description, canBeUndefined, weakBehaviour), DigitalPort {

	companion object {

		fun createPort(portType: PortType): DigitalPort {
			return DigitalPortImpl(portType)
		}

		fun createInput(): DigitalPort {
			return createPort(PortType.INPUT)
		}

		fun createInput(name: String?, description: TranslatableText = TranslatableText()): DigitalPort {
			return DigitalPortImpl(PortType.INPUT, name, description = description)
		}

		fun createInput(logic: Logic, name: String?, bitWidth: BitWidth, description: TranslatableText = TranslatableText()): DigitalPort {
			return DigitalPortImpl(PortType.INPUT, name, logic, bitWidth = bitWidth, description = description)
		}

		fun createInput(trigger: Trigger, name: String?, bitWidth: BitWidth): DigitalPort {
			return DigitalPortImpl(PortType.INPUT, name, trigger = trigger, bitWidth = bitWidth)
		}

		fun createOutput(): DigitalPort {
			return createPort(PortType.OUTPUT)
		}

		fun createOutput(name: String?): DigitalPort {
			return DigitalPortImpl(PortType.OUTPUT, name)
		}

		fun createOutput(logic: Logic): DigitalPort {
			return DigitalPortImpl(PortType.OUTPUT, null, logic)
		}

		fun createOutput(logic: Logic, name: String?, bitWidth: BitWidth): DigitalPort {
			return DigitalPortImpl(PortType.OUTPUT, name, logic, bitWidth = bitWidth)
		}

		fun createTriStateOutput(logic: Logic, name: String?, bitWidth: BitWidth): DigitalPort {
			val port = DigitalPortImpl(PortType.OUTPUT, name, logic, bitWidth = bitWidth, canBeUndefined = true)
			// TODO Configure in init() instead of in factory method
			port.defaultBit = Bit.Undefined
			return port
		}

		fun createOutput(logic: Logic, name: String?, bitWidth: BitWidth, signalRepresentation: DigitalSignalRepresentation): DigitalPort {
			return DigitalPortImpl(PortType.OUTPUT, name, logic, bitWidth = bitWidth, signalRepresentation = signalRepresentation)
		}

		fun createInOut(): DigitalPort {
			val port = DigitalPortImpl(PortType.INOUT, canBeUndefined = true)
			// TODO Configure in init() instead of in factory method
			port.defaultBit = Bit.Undefined
			return port
		}

		fun createInOut(logic: Logic, name: String?, bitWidth: BitWidth): DigitalPort {
			val port = DigitalPortImpl(PortType.INOUT, name, logic, bitWidth = bitWidth, canBeUndefined = true)
			// TODO Configure in init() instead of in factory method
			port.defaultBit = Bit.Undefined
			return port
		}
	}

	/**
	 * Explicitly set default [Bit]. If not set, [defaultDigitalSignal] calculates the default signal based
	 * on the [PortType].
	 */
	private var defaultBit: Bit? = defaultBit

	override fun toString(): String {
		return super.toString() + " BitWidth=$bitWidth"
	}

	init {
		weakBehaviour?.let { this.defaultBit = Bit.Undefined }
	}

	/** ---- [DigitalPort] interface */

	override var bitWidth: BitWidth = bitWidth
		set(value) {
			if (field != value) {
				val oldValue = field
				field = value
				(net as DigitalNet?)?.checkBitWidthCompatibility()
				changeSupport.fire(PROP_BIT_WIDTH, oldValue, field)
			}
		}

	override var logic: Logic = logic
		set(value) {
			if (field != value) {
				val oldValue = field
				field = value
				changeSupport.fire(PROP_LOGIC, oldValue, field)
			}
		}

	override var trigger: Trigger = trigger
		set(value) {
			if (field != value) {
				val oldValue = field
				field = value
				changeSupport.fire(PROP_TRIGGER, oldValue, field)
			}
		}

	override var outputAnnotation: OutputAnnotation = OutputAnnotation.NONE
		set(value) {
			if (field != value) {
				val oldValue = field
				field = value
				changeSupport.fire(PROP_OUTPUT_ANNOTATION, oldValue, field)
			}
		}

	override var signalRepresentation: DigitalSignalRepresentation = signalRepresentation ?: DigitalSignalRepresentation.getSystemDefault()
		set(value) {
			if (field != value) {
				val oldValue = field
				field = value
				changeSupport.fire(PROP_SIGNAL_REPRESENTATION, oldValue, field)
			}
		}

	override fun getDefaultSignal(): DigitalSignal? = defaultDigitalSignal

	override var isAdaptive: Boolean = false

	/** ---- [Port] interface */

	override val incomingSignalDescription: String? get() =
		getIncomingSignal()?.let {
			CurrentDigitalSignalNotation.notation.notate(it, signalRepresentation)
		} ?: ""

	override val outgoingSignalDescription: String?
		get() = getOutgoingSignal()?.let {
			CurrentDigitalSignalNotation.notation.notate(it, signalRepresentation)
		} ?: ""

	override val defaultDigitalSignal: DigitalSignal
		get() {
			if (defaultBit != null) {
				return DigitalSignalFactory.allOf(bitWidth, defaultBit!!)
			}
			if (canBeUndefined) {
				return DigitalSignalFactory.undefined(bitWidth)
			}

			if (portType == PortType.INPUT && !isConnected) {
				return DigitalSignalFactory.undefined(bitWidth)
			}

			// Needed for power-on behaviour, especially for bistable circuits ('Undefined' would not work)
			return DigitalSignalFactory.allOf(bitWidth, Bit.False)
		}

	override fun executionStarted(signalHandler: SignalHandler) {
		storeIncomingSignal(defaultDigitalSignal)
		storeOutgoingSignal(defaultDigitalSignal)
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		super.executionStopped(signalHandler)
		storeIncomingSignal(defaultDigitalSignal)
		storeOutgoingSignal(defaultDigitalSignal)
	}

	/** Fast concrete getter avoiding [Port]/[InputPort] interface dispatch on hot paths. */
	internal val fastIncomingSignal: DigitalSignal
		get() = _incomingSignal ?: defaultDigitalSignal

	/** Fast concrete getter avoiding [Port]/[OutputPort] interface dispatch on hot paths. */
	internal val fastOutgoingSignal: DigitalSignal
		get() = _outgoingSignal ?: defaultDigitalSignal

	/** ---- [OutputPort] */

	override val isOutputFullyUndefined: Boolean get() {
		val outgoingSignal = _outgoingSignal ?: defaultDigitalSignal
		return outgoingSignal !is DefinedWord && outgoingSignal.isFullyUndefined
	}

	override val isOutputPartiallyUndefined: Boolean get() {
		val outgoingSignal = _outgoingSignal ?: defaultDigitalSignal
		return outgoingSignal !is DefinedWord && outgoingSignal.isPartiallyUndefined
	}

	override fun isOutgoingSignalConsistentWith(signal: DigitalSignal?): Boolean =
		isOutputFullyUndefined || ((_outgoingSignal ?: defaultDigitalSignal).isConsistentWith(signal))

	override fun createAccess(): CombinedNetAccess<DigitalSignal> =
		DigitalCombinedNetAccess(this, bitWidth, 0)

	/** ---- [PortImpl] */

	// Should this be a DigitalSignalUtil?
	override fun differingInput(signal: DigitalSignal?): Boolean {
		val prev = _incomingSignal
		if (signal === prev) {
			return false
		}
		if (signal is DefinedWord && prev is DefinedWord) {
			if (signal.bitWidthWidth != prev.bitWidthWidth) return true
			return if (signal.bitWidthWidth <= 32) signal.intValue != prev.intValue else signal.longValue != prev.longValue
		}
		if (signal == null && (prev == null || prev.isFullyUndefined)) {
			return false
		}
		if (prev == null && (signal == null || signal.isFullyUndefined)) {
			return false
		}
		return super.differingInput(signal)
	}

	override fun connectTo(net: Net<DigitalSignal>) {
		super.connectTo(net)
		(net as DigitalNet?)?.checkBitWidthCompatibility()
	}

	override fun disconnect() {
		super.disconnect()
		(net as DigitalNet?)?.checkBitWidthCompatibility()
	}
}