package io.antarescircuit.antares.model.port

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.OutputAnnotation
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.inout.DigitalCircuitInOut
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVertice
import io.antarescircuit.jabbah.io.*

class SubCircuitPort(
	portType: PortType = PortType.INPUT,
	name: String? = null
) : DigitalPortImpl(portType, name), Storable, SubGraphInputPort<DigitalSignal>, SubGraphOutputPort<DigitalSignal> {

	/** ---- [SubGraphPort] interface */

	override fun handleGraphPortChanged(graphPort: GraphPort<*>) {
		if (graphPort is DigitalCircuitInOut) {
			// Bug #803 Cast failed for analog circuits
			if (bitWidth.width != graphPort.bitWidth.width) {
				bitWidth = BitWidth.of(graphPort.bitWidth.width)
			}
		}
	}

	/** ---- [DigitalPortImpl] */

	override fun executionStarted(signalHandler: SignalHandler) {
		if (graphInput != null) {
			// Embedded circuits must not pre-set their signal at start-up, otherwise they
			// might not be properly replaced from outside (bug #1089)
			storeIncomingSignal(null)
			storeOutgoingSignal(null)
		} else {
			super.executionStarted(signalHandler)
		}
	}

	/** ---- [SubGraphInputPort] interface */

	/** Holds the link to the [GraphInput] of the inner [Graph]. Is explicitly set during the execution binding process. */
	override var graphInput: GraphInput<DigitalSignal>? = null

	/** ---- [SubGraphOutputPort] interface */

	override fun propagateSignal(signal: DigitalSignal, signalHandler: SignalHandler) {
		setOutgoingSignalBuffered(signal, signalHandler)
		if (owner is SubGraphVertice) {
			(owner as SubGraphVertice).propagateOutput(this, signal, signalHandler)
		}
	}

	/** ---- [Storable] interface */

	override var isReading: Boolean = false
	override var cachedIdentityHash: Int = 0

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		// empty
	}

	override fun write(writer: StoreWriter) {
		writer.writeInt("portId", portId)
		if (StringUtils.isNotEmpty(name)) {
			writer.writeString("name", name!!)
		}
		writer.writeString("logic", logic.customName)
		writer.writeInt("bitWidth", bitWidth.width)
		writer.writeString("trigger", trigger.customName)
		writer.writeString("type", portType.customName)
		writer.writeString("representation", signalRepresentation.customName)
		if (outputAnnotation != OutputAnnotation.NONE) {
			writer.writeString("outputAnnotation", outputAnnotation.customName)
		}
		if (customCanBeUndefined) {
			writer.writeBoolean("canBeUndefined", customCanBeUndefined)
		}
		if (unconnectedStartValue != null) {
			writer.writeULong("startValue", unconnectedStartValue!!.getValue())
		}
	}

	override fun read(reader: StoreReader) {
		if (reader.hasAttribute("portId")) {
			// Legacy file support. In new files, portId has always to be there
			portId = reader.readInt("portId")
		}
		if (reader.hasAttribute("name")) {
			name = reader.readString("name")
		}
		logic = Logic.withName(reader.readString("logic"))
		if (reader.hasAttribute("bitWidth")) {
			bitWidth = BitWidth.of(reader.readInt("bitWidth"))
		}
		if (reader.hasAttribute("trigger")) {
			trigger = Trigger.withName(reader.readString("trigger"))
		}
		portType = PortType.withName(reader.readString("type"))
		if (reader.hasAttribute("representation")) {
			// Legacy file support. In new files, portId has always to be there
			signalRepresentation = DigitalSignalRepresentation.withName(reader.readString("representation"))
		}
		if (reader.hasAttribute("outputAnnotation")) {
			outputAnnotation = OutputAnnotation.withName(reader.readString("outputAnnotation"))
		}
		if (reader.hasAttribute("canBeUndefined")) {
			customCanBeUndefined = reader.readBoolean("canBeUndefined")
		}
		if (reader.hasAttribute("startValue")) {
			unconnectedStartValue = DigitalSignalFactory.of(bitWidth, reader.readULong("startValue"))
		}
	}
}