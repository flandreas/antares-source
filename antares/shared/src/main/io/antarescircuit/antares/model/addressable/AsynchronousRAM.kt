package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.ADDRESS_PORT_NAME
import io.antarescircuit.antares.model.addressable.AddressableVertice.Companion.DATA_PORT_NAME
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.Translation
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileStorable

/**
 * A random access memory that behaves like an asynchronous static RAM chip, with a bidirectional D
 * and the active-low controls CE, OE and WE. Its state follows the current input levels, not the order
 * in which they change.
 *
 * D outputs the cell at A while CE = 0, OE = 0 and WE = 1 and is released otherwise. While CE = 0 and
 * WE = 0, the cell at A follows D, so it keeps the data present when the write ends. Nothing is written
 * while CE or WE is undefined. A change of A during a write is reported, since a real chip would write
 * into other cells.
 */
class AsynchronousRAM : AbstractRAM<AsynchronousRAM>(AsynchronousRAMCalculator()) {

    companion object {
        private const val BASE_RESOURCE_KEY = "library.element.AsynchronousRAM"
        private val TYPE get() = Translations.getString("$BASE_RESOURCE_KEY.name")
        private val TYPE_DESC get() = Translations.getOptionalString("$BASE_RESOURCE_KEY.desc")

        const val CHIP_ENABLE_PORT_NAME = "CE"
        const val OUTPUT_ENABLE_PORT_NAME = "OE"
        const val WRITE_ENABLE_PORT_NAME = "WE"

        private val ADDRESS_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.ram.addressPort.desc"))
        private val DATA_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.asynchronousRam.dataPort.desc"))
        private val CHIP_ENABLE_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.asynchronousRam.chipEnablePort.desc"))
        private val OUTPUT_ENABLE_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.asynchronousRam.outputEnablePort.desc"))
        private val WRITE_ENABLE_PORT_DESC get() = TranslatableText(Translation.ofStaticKey("antares.asynchronousRam.writeEnablePort.desc"))
    }

    override var type: String = TYPE
    override var typeDesc: String? = TYPE_DESC

    override val separateDataPorts: Boolean get() = false

    /** Whether a write is in progress, i.e. CE = 0 and WE = 0 at the last calculation. */
    var isWriting: Boolean = false

    /** The address at the start of the current write, `null` if it was undefined. */
    var writeAddress: Int? = null

    /** Whether an address change has already been reported for the current write. */
    var isAddressChangeReported: Boolean = false

    /** Whether D outputs the cell at A, i.e. CE = 0, OE = 0 and WE = 1. */
    val isOutputEnabled: Boolean
        get() = getChipEnableInput().getIncomingSignal().level() == false &&
            getOutputEnableInput().getIncomingSignal().level() == false &&
            getWriteEnableInput().getIncomingSignal().level() == true

    override val isDrivingDataPort: Boolean get() = isOutputEnabled

    init {
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = ADDRESS_PORT_NAME, bitWidth = BitWidth.BW_8, description = ADDRESS_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INOUT, name = DATA_PORT_NAME, bitWidth = BitWidth.BW_8, description = DATA_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = CHIP_ENABLE_PORT_NAME, logic = Logic.NEGATIVE, description = CHIP_ENABLE_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = OUTPUT_ENABLE_PORT_NAME, logic = Logic.NEGATIVE, description = OUTPUT_ENABLE_PORT_DESC))
        addPort(DigitalPortImpl(portType = PortType.INPUT, name = WRITE_ENABLE_PORT_NAME, logic = Logic.NEGATIVE, description = WRITE_ENABLE_PORT_DESC))
    }

    fun getChipEnableInput(): DigitalPort = getPort<DigitalSignal>(CHIP_ENABLE_PORT_NAME) as DigitalPort

    fun getOutputEnableInput(): DigitalPort = getPort<DigitalSignal>(OUTPUT_ENABLE_PORT_NAME) as DigitalPort

    fun getWriteEnableInput(): DigitalPort = getPort<DigitalSignal>(WRITE_ENABLE_PORT_NAME) as DigitalPort

    /** The chip select of an [AsynchronousRAM] is the active-low CE. */
    override fun getChipSelectInput(): DigitalPort = getChipEnableInput()

    /** ---- [Addressable] interface */

    override val isSelected: Boolean get() = getChipEnableInput().getIncomingSignal().level() == false

    /** ---- [Actor] interface */

    override fun executionInitializeNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
        isWriting = false
        writeAddress = null
        isAddressChangeReported = false
        super.executionInitializeNonVolatile(signalHandler, nonVolatileData)
    }
}
