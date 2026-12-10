package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.model.vertice.AdjustableBitWidth
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.ADDRESS_PORT_NAME
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.CHIP_SELECT_PORT_NAME
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.DATA_PORT_NAME
import io.antarescircuit.antares.model.gate.AbstractLogicGate
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.IssueSeverity
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.Translation
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.SignalUtil
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatile
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileStorable
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter
import io.antarescircuit.jabbah.io.StringStorable


/**
 * Represents a random access (i.e. writable) memory whose address width and data width can be specified.
 *
 * The content of a [RAM] is cleared when execution is started, which is why a [RAM] is not editable
 * in edit mode. With [loadDataSource] it is then loaded from [dataSource].
 */
class RAM(
	hasClock: Boolean = true,
	separateDataPorts: Boolean = false
) : AbstractAddressable<RAM>(RAMCalculator()), NonVolatile {

	companion object {

		private const val BASE_RESOURCE_KEY = "library.element.RAM"
		private val TYPE get() = Translations.getString("$BASE_RESOURCE_KEY.name")
		private val TYPE_DESC get() = Translations.getOptionalString("$BASE_RESOURCE_KEY.desc")

		private const val WRITE_PORT_NAME = "WR"
		private const val CLEAR_PORT_NAME = "CLR"
		private const val CLOCK_PORT_NAME = "CLK"
		private const val DATA_INPUT_PORT_NAME = "DI"

		private val ADDRESS_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.addressPort.desc"))
		private val CHIP_SELECT_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.chipSelectPort.desc"))
		private val DATA_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.dataPort.desc"))
		private val DATA_INPUT_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.dataInputPort.desc"))
		private val DATA_OUTPUT_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.dataOutputPort.desc"))

		private val WRITE_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.writePort.desc"))
		private val CLEAR_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.clearPort.desc"))
		private val CLOCK_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.clockPort.desc"))
	}

	override var type: String = TYPE
	override var typeDesc: String? = TYPE_DESC

	/** Determines whether this [RAM] has a clock input. */
	var hasClock: Boolean = false
		set(value) {
			if (value != field) {
				field = value
				if (value) {
					val clockPort = DigitalPortImpl(portType = PortType.INPUT, name = CLOCK_PORT_NAME, description = CLOCK_PORT_DESC)
					clockPort.trigger = Trigger.EDGE
					addPort(clockPort)
				} else {
					removePort(getPort<DigitalSignal>(CLOCK_PORT_NAME))
				}
			}
		}

	override var nonVolatile: Boolean = false

	/** The D signal last sent to the net, so that a write releases a shared D once. */
	private var flushedDataSignal: DigitalSignal? = null

	/**
	 * Represents the last value of the address input, but gets only updated when the chip is selected (CS).
	 * Can be used for displaying the "current" (i.e. last) selected address.
	 */
	var currentSelectedAddress: Int = 0

	/**
	 * Allows application of [RAM] to disable the [AdjustableBitWidth] property. Used e.g. by the Video RAM,
	 * whose [BitWidth] for the data and address ports are determined by other properties.
	 */
	var isAdjustableBitWidth: Boolean = true

	/**
	 * If `true`, this [RAM] has two separate uni-directional ports for data input and output.
	 * If `false`, it has one bidirectional data input/output port.
	 */
	var separateDataPorts: Boolean = false
		set(value) {
			if (value != field) {
				field = value
				if (value) {
					val dataInputPort = DigitalPortImpl(portType = PortType.INPUT, bitWidth = dataWidth, name = DATA_INPUT_PORT_NAME, description = DATA_INPUT_PORT_DESC)
					addPort(dataInputPort)
					getPort<DigitalSignal>(DATA_PORT_NAME).portType = PortType.OUTPUT
					getPort<DigitalSignal>(DATA_PORT_NAME).description = Description(DATA_OUTPUT_PORT_DESC)
				} else {
					removePort(getPort<DigitalSignal>(DATA_INPUT_PORT_NAME))
					getPort<DigitalSignal>(DATA_PORT_NAME).portType = PortType.INOUT
					getPort<DigitalSignal>(DATA_PORT_NAME).description = Description(DATA_PORT_DESC)
				}
			}
		}

	val isWrite: Boolean get() = getWriteInput().getIncomingSignal() == DigitalSignalFactory.of(true)
	val isRead: Boolean get() = getWriteInput().getIncomingSignal() == DigitalSignalFactory.of(false)
	val isChipSelected: Boolean get() = getChipSelectInput().getIncomingSignal() != DigitalSignalFactory.of(true)
	val isChipNotSelected: Boolean get() = getChipSelectInput().getIncomingSignal() == DigitalSignalFactory.of(false)

	init {
		propagationDelay = AbstractLogicGate.DEFAULT_PROPAGATION_DELAY
		addPort(DigitalPortImpl(portType = PortType.INPUT, name = ADDRESS_PORT_NAME, bitWidth = BitWidth.BW_8, description = ADDRESS_PORT_DESC))
		addPort(DigitalPortImpl(portType = PortType.INPUT, name = CHIP_SELECT_PORT_NAME, description = CHIP_SELECT_PORT_DESC))
		addPort(DigitalPortImpl(portType = PortType.INPUT, name = WRITE_PORT_NAME, description = WRITE_PORT_DESC))
		addPort(DigitalPortImpl(portType = PortType.INPUT, name = CLEAR_PORT_NAME, description = CLEAR_PORT_DESC))
		addPort(DigitalPortImpl(portType = PortType.INOUT, name = DATA_PORT_NAME, bitWidth = BitWidth.BW_8, description = DATA_PORT_DESC))

		this.hasClock = hasClock
		this.separateDataPorts = separateDataPorts
	}

	/** ---- [Addressable] interface */

	override val storesCells: Boolean get() = false

	override val isSelected: Boolean get() = getChipSelectInput().getIncomingSignal() == DigitalSignalFactory.of(true)

	override val currentAddress: Int get() = currentSelectedAddress

	override val disassemblyWidth: Int get() = 0

	override fun disassemblyAt(address: Int): String = ""

	override fun updateDataPortBitWidth(bitWidth: BitWidth) {
		super.updateDataPortBitWidth(bitWidth)
		if (separateDataPorts) {
			getDataInput()!!.bitWidth = bitWidth
		}
	}

	/** ---- [Storable] */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writeString("addressBitWidth", addressWidth.customName)
		writer.writeString("dataBitWidth", dataWidth.customName)
		writer.writeBoolean("clock", hasClock)
		if (nonVolatile) {
			writer.writeBoolean("nonVolatile", nonVolatile)
		}
		if (separateDataPorts) {
			writer.writeBoolean("separateDataPorts", separateDataPorts)
		}
		if (loadDataSource) {
			writer.writeBoolean("loadDataSource", loadDataSource)
		}
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		addressWidth = BitWidth.withName(reader.readString("addressBitWidth"))
		dataWidth = BitWidth.withName(reader.readString("dataBitWidth"))
		hasClock = reader.readBoolean("clock")
		if (reader.hasAttribute("nonVolatile")) {
			nonVolatile = reader.readBoolean("nonVolatile")
		}
		if (reader.hasAttribute("separateDataPorts")) {
			separateDataPorts = reader.readBoolean("separateDataPorts")
		}
		if (reader.hasAttribute("loadDataSource")) {
			loadDataSource = reader.readBoolean("loadDataSource")
		}
	}

	/** ---- [Actor] interface */

	override fun executionInitializeNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
		super<AbstractAddressable>.executionInitializeNonVolatile(signalHandler, nonVolatileData)
		currentSelectedAddress = 0
		clear()
		if (nonVolatile) {
			nonVolatileData?.let {
				val m = it.getContent("memory")
				if (m is StringStorable) {
					CompressedMemoryDump.read(memory, m.content)
				}
			}
		}
		if (loadDataSource && StringUtils.isNotBlank(dataSource)) {
			try {
				loadFromDataSource()
				update()
			} catch (e: Exception) {
				BaseModule.eventBus.post(IssueImpl(
					IssueSeverity.Warning,
					Translations.getString("RAM.loadDataSource.loadError.txt"),
					e.message,
					"RAM (ID $id)",
					null)
				)
			}
		}
		getDataPort().setOutgoingSignalBuffered(DigitalSignalFactory.undefined(dataWidth), signalHandler)
		flushedDataSignal = null
	}

	override fun executionStoppedNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
		super<AbstractAddressable>.executionStoppedNonVolatile(signalHandler, nonVolatileData)
		if (nonVolatile) {
			nonVolatileData?.let {
				it.addChild(
					NonVolatileStorable(id).apply {
						setContent("memory", StringStorable(CompressedMemoryDump.write(memory, dataWidth)))
					}
				)
			}
		}
		clear()
	}

	/** ---- [CalculatingVertice] interface */

	override fun flush(signalHandler: SignalHandler, data: ActorData) {
		// A shared D sends its undefined value only once when writing: sending it again would revoke the data of parallel RAMs (#270)
		val dataSignal = getDataPort().getOutgoingSignal()
		if (isRead || separateDataPorts || SignalUtil.differ(dataSignal, flushedDataSignal)) {
			super.flush(signalHandler, data)
			flushedDataSignal = dataSignal
		}
	}

	override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean =
		if (isAdjustableBitWidth) {
			super.adjustBitWidth(portId, bitWidth)
		} else {
			false
		}

	/** ---- [RAM] */

	fun getWriteInput(): DigitalPort = getPort<DigitalSignal>(WRITE_PORT_NAME) as DigitalPort

	fun getClearInput(): DigitalPort {
		val clearPort = getPort<DigitalSignal>(CLEAR_PORT_NAME)
		return clearPort as DigitalPort
	}

	fun getClockInput(): DigitalPort? {
		if (!hasClock) {
			return null
		}
		return getPort<DigitalSignal>(CLOCK_PORT_NAME) as DigitalPort
	}

	fun getDataInput(): DigitalPort? {
		if (!separateDataPorts) {
			return null
		}
		return getPort<DigitalSignal>(DATA_INPUT_PORT_NAME) as DigitalPort
	}

	fun getEffectiveDataInput(): DigitalPort {
		return if (separateDataPorts) {
			getPort<DigitalSignal>(DATA_INPUT_PORT_NAME) as DigitalPort
		} else {
			getPort<DigitalSignal>(DATA_PORT_NAME) as DigitalPort
		}
	}

	fun read(address: Int): ULong = memory.read(address)

	fun write(address: Int, value: ULong, signalHandler: SignalHandler? = null) {
		val oldValue = memory.read(address)
		memory.write(address, value)
		notifyDataChanged(address, oldValue, value)
		stateChanged(signalHandler)
	}
}