package io.antarescircuit.antares.model.addressable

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
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.SampledGraphActorData
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileStorable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

/**
 * A random access memory whose inputs are sampled at the rising edge of CLK, like the registered
 * memories of FPGAs. All control inputs are active high and the port ids don't depend on the options.
 *
 * At a rising edge while CS = 1, WR = 1 writes D (DI) into address A, and WR = 0 reads address A
 * into the output register. A write also loads the written data into the output register.
 * D outputs the register while CS = 1 and WR = 0 and is released otherwise; with [separateDataPorts],
 * D always outputs the register.
 */
class SynchronousRAM(
    separateDataPorts: Boolean = false,
) : AbstractRAM<SynchronousRAM>(SynchronousRAMCalculator()) {

    companion object {
        private const val BASE_RESOURCE_KEY = "library.element.SynchronousRAM"
        private val TYPE get() = Translations.getString("$BASE_RESOURCE_KEY.name")
        private val TYPE_DESC get() = Translations.getOptionalString("$BASE_RESOURCE_KEY.desc")

        const val WRITE_PORT_NAME = "WR"
        const val CLOCK_PORT_NAME = "CLK"
        const val DATA_INPUT_PORT_NAME = "DI"

        private val ADDRESS_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.addressPort.desc"))
        private val CHIP_SELECT_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.synchronousRam.chipSelectPort.desc"))
        private val WRITE_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.synchronousRam.writePort.desc"))
        private val CLOCK_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.synchronousRam.clockPort.desc"))
        private val DATA_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.synchronousRam.dataPort.desc"))
        private val DATA_INPUT_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.dataInputPort.desc"))
        private val DATA_OUTPUT_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.synchronousRam.dataOutputPort.desc"))
    }

    override var type: String = TYPE
    override var typeDesc: String? = TYPE_DESC

    /** The data read or written at the last rising clock edge, or `null` if undefined. */
    var outputRegister: DigitalSignal? = null

    /**
     * If `true`, data is written at DI and D is an output. If `false`, D is a bidirectional port.
     * DI always gets the port id following the fixed ports.
     */
    override var separateDataPorts: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                if (value) {
                    addPort(DigitalPortImpl(portType = PortType.INPUT, bitWidth = dataWidth, name = DATA_INPUT_PORT_NAME, description = DATA_INPUT_PORT_DESC))
                    getDataPort().portType = PortType.OUTPUT
                    getDataPort().description = Description(DATA_OUTPUT_PORT_DESC)
                } else {
                    removePort(getPort<DigitalSignal>(DATA_INPUT_PORT_NAME))
                    getDataPort().portType = PortType.INOUT
                    getDataPort().description = Description(DATA_PORT_DESC)
                }
            }
        }

    /** Whether the bidirectional D outputs the register, i.e. CS = 1 and WR = 0. */
    val isOutputEnabled: Boolean
        get() = getChipSelectInput().getIncomingSignal() == DigitalSignalFactory.of(true) &&
            getWriteInput().getIncomingSignal() == DigitalSignalFactory.of(false)

    override val isDrivingDataPort: Boolean get() = isOutputEnabled

    init {
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = ADDRESS_PORT_NAME, bitWidth = BitWidth.BW_8, description = ADDRESS_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INOUT, name = DATA_PORT_NAME, bitWidth = BitWidth.BW_8, description = DATA_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = CHIP_SELECT_PORT_NAME, description = CHIP_SELECT_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = WRITE_PORT_NAME, description = WRITE_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = CLOCK_PORT_NAME, description = CLOCK_PORT_DESC).apply {
            trigger = Trigger.EDGE
        })
        this.separateDataPorts = separateDataPorts
    }

    fun getWriteInput(): DigitalPort = getPort<DigitalSignal>(WRITE_PORT_NAME) as DigitalPort

    fun getClockInput(): DigitalPort = getPort<DigitalSignal>(CLOCK_PORT_NAME) as DigitalPort

    override fun getDataInput(): DigitalPort? =
        if (separateDataPorts) {
            getPort<DigitalSignal>(DATA_INPUT_PORT_NAME) as DigitalPort
        } else {
            null
        }

    /** Samples all inputs at a clock change, so that inputs changing in the same step don't race the edge. */
    override fun createActorData(inputPort: InputPort<*>?, force: Boolean, signal: Any?): GraphActorData =
        if (inputPort === getClockInput()) {
            SampledGraphActorData(inputPort, getInputs(), force)
        } else {
            super.createActorData(inputPort, force, signal)
        }

    /** ---- [Addressable] interface */

    override val isSelected: Boolean get() = getChipSelectInput().getIncomingSignal() == DigitalSignalFactory.of(true)

    override fun updateDataPortBitWidth(bitWidth: BitWidth) {
        super.updateDataPortBitWidth(bitWidth)
        getDataInput()?.bitWidth = bitWidth
    }

    /** ---- [Storable] */

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (separateDataPorts) {
            writer.writeBoolean("separateDataPorts", separateDataPorts)
        }
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        if (reader.hasAttribute("separateDataPorts")) {
            separateDataPorts = reader.readBoolean("separateDataPorts")
        }
    }

    /** ---- [Actor] interface */

    override fun executionInitializeNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
        outputRegister = null
        super.executionInitializeNonVolatile(signalHandler, nonVolatileData)
    }
}
