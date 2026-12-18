package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.model.vertice.AdjustableBitWidth
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.ADDRESS_PORT_NAME
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.CHIP_SELECT_PORT_NAME
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.DATA_PORT_NAME
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.Translation
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter


/**
 * The deprecated random access memory with an optional clock and active-high control inputs.
 * [SynchronousRAM] and [AsynchronousRAM] replace it; it is kept so that existing circuits keep their behavior.
 *
 * The content of a [RAM] is cleared when execution is started, which is why a [RAM] is not editable
 * in edit mode. With [loadDataSource] it is then loaded from [dataSource].
 */
class RAM(
    hasClock: Boolean = true,
    separateDataPorts: Boolean = false
) : AbstractRAM<RAM>(RAMCalculator()) {

    companion object {

        private const val BASE_RESOURCE_KEY = "library.element.RAM"
        /** The type name, also used in the label of every RAM view. */
        val TYPE get() = Translations.getString("$BASE_RESOURCE_KEY.name")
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

    /**
     * Allows application of [RAM] to disable the [AdjustableBitWidth] property. Used e.g. by the Video RAM,
     * whose [BitWidth] for the data and address ports are determined by other properties.
     */
    var isAdjustableBitWidth: Boolean = true

    /**
     * If `true`, this [RAM] has two separate uni-directional ports for data input and output.
     * If `false`, it has one bidirectional data input/output port.
     */
    override var separateDataPorts: Boolean = false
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

    override val isDrivingDataPort: Boolean get() = isRead

    init {
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = ADDRESS_PORT_NAME, bitWidth = BitWidth.BW_8, description = ADDRESS_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = CHIP_SELECT_PORT_NAME, description = CHIP_SELECT_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = WRITE_PORT_NAME, description = WRITE_PORT_DESC))
        // Clears on changes only, so it can stay unconnected
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = CLEAR_PORT_NAME, description = CLEAR_PORT_DESC).apply { isOptional = true })
        addPort(DigitalPortImpl(portType = PortType.INOUT, name = DATA_PORT_NAME, bitWidth = BitWidth.BW_8, description = DATA_PORT_DESC))

        this.hasClock = hasClock
        this.separateDataPorts = separateDataPorts
    }

    /** ---- [Addressable] interface */

    override val isSelected: Boolean get() = getChipSelectInput().getIncomingSignal() == DigitalSignalFactory.of(true)

    override fun updateDataPortBitWidth(bitWidth: BitWidth) {
        super.updateDataPortBitWidth(bitWidth)
        if (separateDataPorts) {
            getDataInput()!!.bitWidth = bitWidth
        }
    }

    /** ---- [Storable] */

    override fun write(writer: StoreWriter) {
        super.write(writer)
        writer.writeBoolean("clock", hasClock)
        if (separateDataPorts) {
            writer.writeBoolean("separateDataPorts", separateDataPorts)
        }
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        hasClock = reader.readBoolean("clock")
        if (reader.hasAttribute("separateDataPorts")) {
            separateDataPorts = reader.readBoolean("separateDataPorts")
        }
    }

    /** ---- [CalculatingVertice] interface */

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

    override fun getDataInput(): DigitalPort? {
        if (!separateDataPorts) {
            return null
        }
        return getPort<DigitalSignal>(DATA_INPUT_PORT_NAME) as DigitalPort
    }
}
