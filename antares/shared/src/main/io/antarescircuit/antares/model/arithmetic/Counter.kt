package io.antarescircuit.antares.model.arithmetic

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Logic.*
import io.antarescircuit.antares.model.OutputAnnotation
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.gate.effectiveGateInputBit
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.GraphElement
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.model.SampledGraphActorData
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class Counter(
	bitWidth: BitWidth = BitWidth.BW_4,
	branchCount: BranchCount = BranchCount.BC_4
) : CalculatingVertice(CALCULATOR) {

	companion object {

		private const val BASE_RESOURCE_KEY = "library.element.Counter"

		private val TYPE get() = Translations.getString("${BASE_RESOURCE_KEY}.name")
		private val TYPE_DESC get() = Translations.getOptionalString("${BASE_RESOURCE_KEY}.desc")

		/** The ID of the first data (input) port. */
		internal const val DATA_START_PORT_ID = 8

		const val STATE_CHANGED_VALUE = "counter.value"

		const val ENABLE_OUTPUT_BASE_KEY = "$BASE_RESOURCE_KEY.enableOutput"
		const val ENABLE_INPUT_BASE_KEY = "$BASE_RESOURCE_KEY.enableInput"
		const val MAXIMUM_VALUE_BASE_KEY = "$BASE_RESOURCE_KEY.maximumValue"
		const val CLOCK_BASE_KEY = "$BASE_RESOURCE_KEY.clock"
		const val MASTER_SLAVE_BASE_KEY = "$BASE_RESOURCE_KEY.masterSlave"
		const val LOAD_COUNT_BASE_KEY = "$BASE_RESOURCE_KEY.loadCount"
		const val UP_DOWN_BASE_KEY = "$BASE_RESOURCE_KEY.upDown"

		val CALCULATOR = object : VerticeCalculator<Counter> {
			override fun calculate(vertice: Counter, data: GraphActorData, signalHandler: SignalHandler) {
				if (vertice.isAsserted(vertice.resetInput, data)) {
					vertice.pendingValue = null
					vertice.value = 0UL
					vertice.publishValue(signalHandler)
				} else if (!signalHandler.isInitializationEvent && data.changedPort == vertice.clockInput) {
					if (vertice.isAsserted(vertice.clockInput, data)) {
						if (vertice.isAsserted(vertice.enableInput, data)) {
							if (vertice.isAsserted(vertice.loadCountInput, data)) {
								vertice.load(data, signalHandler)
							} else {
								vertice.count(data, signalHandler)
							}
						}
					} else if (vertice.masterSlave) {
						vertice.pendingValue?.let {
							vertice.value = it
							vertice.pendingValue = null
							vertice.publishValue(signalHandler)
						}
					}
				} else if (data.changedPort == vertice.enableOutput) {
					vertice.publishValue(signalHandler)
				}
			}
		}
	}

	val dataElementBitWidth: BitWidth get() = BitWidth.of(bitWidth.width / branchCount.count)

	val supportedBranchCounts: List<BranchCount> get() = BranchCount.forBitWidth(bitWidth, includeSingleBranch = true)

	val clockInput: DigitalPort get() = getPort<DigitalSignal>(1) as DigitalPort
	val enableInput: DigitalPort get() = getPort<DigitalSignal>(2) as DigitalPort
	val enableOutput: DigitalPort get() = getPort<DigitalSignal>(3) as DigitalPort
	val upDownInput: DigitalPort get() = getPort<DigitalSignal>(4) as DigitalPort
	val loadCountInput: DigitalPort get() = getPort<DigitalSignal>(5) as DigitalPort
	val resetInput: DigitalPort get() = getPort<DigitalSignal>(6) as DigitalPort
	val carryOutOutput: DigitalPort get() = getPort<DigitalSignal>(7) as DigitalPort

	/** The current [Counter] value. */
	var value: ULong = 0UL
		private set

	/** Value sampled on the active clock edge, awaiting the opposite edge. */
	private var pendingValue: ULong? = null

	/** ---- Properties */

	var masterSlave: Boolean = false
		set(value) {
			if (field != value) {
				field = value
				pendingValue = null
				updateDataOutputAnnotations()
				stateChanged()
			}
		}

	var bitWidth: BitWidth = bitWidth
		set(value) {
			if (field != value) {
				val wasFullRange = maximumValue == field.maxValue
				field = value
				maximumValue = if (wasFullRange) value.maxValue else maximumValue.coerceAtMost(value.maxValue)
				if (branchCount !in supportedBranchCounts) {
					branchCount = supportedBranchCounts.first()
				}
				updateDataPorts()
				stateChanged()
			}
		}

	var branchCount: BranchCount = branchCount
		set(value) {
			if (field != value) {
				if (value in supportedBranchCounts) {
					field = value
					updateDataPorts()
					stateChanged()
				}
			}
		}

	/** Inclusive upper limit; defaults to the full range of [bitWidth]. */
	var maximumValue: ULong = bitWidth.maxValue
		set(value) {
			require(value <= bitWidth.maxValue) { "Maximum value must fit the counter bit width" }
			if (field != value) {
				field = value
				stateChanged()
			}
		}

	var clockLogic: Logic
		get() = clockInput.logic
		set(value) {
			if (clockInput.logic != value) {
				clockInput.logic = value
				stateChanged()
			}
		}

	var loadCountLogic: Logic
		get() = loadCountInput.logic
		set(value) {
			if (loadCountInput.logic != value) {
				loadCountInput.logic = value
				stateChanged()
			}
		}

	var upDownLogic: Logic
		get() = upDownInput.logic
		set(value) {
			if (upDownInput.logic != value) {
				upDownInput.logic = value
				stateChanged()
			}
		}

	var enableInputLogic: Logic
		get() = enableInput.logic
		set(value) {
			if (enableInput.logic != value) {
				enableInput.logic = value
				updateEnableInputLogicDesc()
				stateChanged()
			}
		}

	var enableOutputLogic: Logic
		get() = enableOutput.logic
		set(value) {
			if (enableOutput.logic != value) {
				enableOutput.logic = value
				updateEnableOutputLogicDesc()
				stateChanged()
			}
		}

	/** ---- Life cycle */

	init {
		require(branchCount in supportedBranchCounts) { "Unsupported counter branch count $branchCount for bit width $bitWidth" }
		propagationDelay = LongValueImpl(100)
		addControlPorts()
		addDataPorts()
	}

	private fun addControlPorts() {
		addPort(DigitalPortImpl(INPUT, name = "CLK", trigger = Trigger.EDGE))
		addPort(DigitalPortImpl(INPUT, name = "EN", logic = NEGATIVE))
		addPort(DigitalPortImpl(INPUT, name = "OE", logic = NEGATIVE))
		addPort(DigitalPortImpl(INPUT, name = "Up\\/!(Down)", logic = NEGATIVE))
		addPort(DigitalPortImpl(INPUT, name = "LD\\/!(CNT)", logic = POSITIVE))
		addPort(DigitalPortImpl(INPUT, name = "R"))
		addPort(DigitalPortImpl(OUTPUT, name = "CO"))

		updateEnableInputLogicDesc()
		updateEnableOutputLogicDesc()
	}

	private fun addDataPorts() {
		val bw = dataElementBitWidth
		for (i in 0 until bitWidth.width step bw.width) {
			addPort(DigitalPortImpl(INPUT, "$i", bitWidth = bw))
			addPort(DigitalPortImpl(OUTPUT, "O$i", bitWidth = bw))
		}
		updateDataOutputAnnotations()
	}

	private fun updateDataOutputAnnotations() {
		val annotation = if (masterSlave) OutputAnnotation.MASTER_SLAVE else OutputAnnotation.NONE
		for (i in 0 until branchCount.count) {
			getDataOutput(i).outputAnnotation = annotation
		}
	}

	override fun executionInitialize(signalHandler: SignalHandler) {
		super.executionInitialize(signalHandler)
		value = 0UL
		pendingValue = null
		publishValue(signalHandler)
	}

	/** --- [GraphElement] */

	override val type: String get() = TYPE
	override val typeDesc: String? get() = TYPE_DESC

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		bitWidth.write("bitWidth", writer)
		writer.writeInt("branchCount", branchCount.count)
		writer.writeULong("maximumValue", maximumValue)
		writer.writeBoolean("masterSlave", masterSlave)
		writer.writeString("clockLogic", clockLogic.customName)
		writer.writeString("loadCountLogic", loadCountLogic.customName)
		writer.writeString("upDownLogic", upDownLogic.customName)
		writer.writeString("enableOutputLogic", enableOutputLogic.customName)
		writer.writeString("enableInputLogic", enableInputLogic.customName)
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		bitWidth = BitWidth.read("bitWidth", reader)
		branchCount = BranchCount.withCount(reader.readInt("branchCount"))
		maximumValue = if (reader.hasAttribute("maximumValue")) reader.readULong("maximumValue") else bitWidth.maxValue
		masterSlave = reader.hasAttribute("masterSlave") && reader.readBoolean("masterSlave")
		clockLogic = if (reader.hasAttribute("clockLogic")) Logic.withName(reader.readString("clockLogic")) else POSITIVE
		loadCountLogic = if (reader.hasAttribute("loadCountLogic")) Logic.withName(reader.readString("loadCountLogic")) else POSITIVE
		upDownLogic = if (reader.hasAttribute("upDownLogic")) Logic.withName(reader.readString("upDownLogic")) else NEGATIVE
		enableInputLogic = if (reader.hasAttribute("enableInputLogic")) Logic.withName(reader.readString("enableInputLogic")) else NEGATIVE
		enableOutputLogic = if (reader.hasAttribute("enableOutputLogic")) Logic.withName(reader.readString("enableOutputLogic")) else NEGATIVE
	}

	/** ---- [Counter] */

	/** Starts with 0. */
	fun getDataInput(dataElemIndex: Int): DigitalPort =
		getPort<DigitalSignal>(DATA_START_PORT_ID + 2 * dataElemIndex) as DigitalPort

	/** Starts with 0. */
	fun getDataOutput(dataElemIndex: Int): DigitalPort =
		getPort<DigitalSignal>(DATA_START_PORT_ID + 2 * dataElemIndex + 1) as DigitalPort

	private fun updateDataPorts() {
		removeLastPorts(DATA_START_PORT_ID - 1)
		addDataPorts()
	}

	override fun createActorData(inputPort: InputPort<*>?, force: Boolean, signal: Any?): GraphActorData =
		if (inputPort == clockInput || inputPort == resetInput) {
			SampledGraphActorData.fromPorts(inputPort, getPorts(), force)
		} else {
			super.createActorData(inputPort, force, signal)
		}

	private fun isAsserted(port: DigitalPort, data: GraphActorData): Boolean =
		port.logic.evaluate(effectiveGateInputBit(data.getSignal<DigitalSignal>(port.portId)!!.bitAt(0)).isSet)

	private fun load(data: GraphActorData, signalHandler: SignalHandler) {
		var loadedValue = 0UL
		for (i in 0 until branchCount.count) {
			val signal = data.getSignal<DigitalSignal>(getDataInput(i).portId)!!
			val part = signal.toLong() ?: return
			loadedValue = loadedValue.or(part.shl(i * dataElementBitWidth.width))
		}
		updateValue(loadedValue, signalHandler)
	}

	private fun count(data: GraphActorData, signalHandler: SignalHandler) {
		val nextValue = if (isAsserted(upDownInput, data)) {
			if (value >= maximumValue) 0UL else value + 1UL
		} else {
			if (value == 0UL) maximumValue else value - 1UL
		}
		updateValue(nextValue, signalHandler)
	}

	private fun updateValue(nextValue: ULong, signalHandler: SignalHandler) {
		if (masterSlave) {
			pendingValue = nextValue
		} else {
			value = nextValue
			publishValue(signalHandler)
		}
	}

	private fun publishValue(signalHandler: SignalHandler) {
		var v = value

		// Iterator over data outputs
		for (portIndex in DATA_START_PORT_ID - 1 + 1 until portsCount step 2) {
			val outputPort = getPortAtIndex<DigitalSignal>(portIndex) as DigitalPort
			if (enableOutput.asserted) {
				val signal = DigitalSignalFactory.of(dataElementBitWidth, v.and(dataElementBitWidth.maxValue))
				outputPort.setOutgoingSignalBuffered(signal, signalHandler)
			} else {
				outputPort.setOutgoingSignalBuffered(DigitalSignalFactory.undefined(dataElementBitWidth), signalHandler)
			}

			v = v.shr(dataElementBitWidth.width)
		}

		carryOutOutput.setOutgoingSignalBuffered(DigitalSignalFactory.of(value == maximumValue), signalHandler)

		stateChanged(signalHandler, STATE_CHANGED_VALUE)
	}

	private fun updateEnableInputLogicDesc() {
		enableInput.description = when (enableInputLogic) {
			POSITIVE -> Description(TranslatableText(Translations.getString("${ENABLE_INPUT_BASE_KEY}.pos.desc")))
			NEGATIVE -> Description(TranslatableText(Translations.getString("${ENABLE_INPUT_BASE_KEY}.neg.desc")))
		}
	}

	private fun updateEnableOutputLogicDesc() {
		enableOutput.description = when (enableOutputLogic) {
			POSITIVE -> Description(TranslatableText(Translations.getString("${ENABLE_OUTPUT_BASE_KEY}.pos.desc")))
			NEGATIVE -> Description(TranslatableText(Translations.getString("${ENABLE_OUTPUT_BASE_KEY}.neg.desc")))
		}
	}
}
