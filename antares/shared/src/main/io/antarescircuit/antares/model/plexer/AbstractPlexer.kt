package io.antarescircuit.antares.model.plexer

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.PortCount.TWO
import io.antarescircuit.antares.model.gate.effectiveGateInputBit
import io.antarescircuit.antares.model.gate.effectiveGateInputWord
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.GraphElement
import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

/** Shared controls, port numbering and execution for both routing directions. */
abstract class AbstractPlexer(
    private val baseKey: String,
    private val commonPortType: PortType,
    private val portsChanged: String,
) : CalculatingVertice(CALCULATOR) {

    companion object {
        private val DEF_BIT_WIDTH = BW_1
        private val DEF_SELECTOR_BITS_COUNT = TWO
        private const val DEF_USE_ENABLE_PORT = true
        private val DEF_ENABLE_LOGIC = Logic.NEGATIVE

        private val CALCULATOR = object : VerticeCalculator<AbstractPlexer> {
            override fun calculate(vertice: AbstractPlexer, data: GraphActorData, signalHandler: SignalHandler) {
                val signal = vertice.selectedSignal(data)
                vertice.writeOutputs(signal, signalHandler)
            }
        }
    }

    /** The number of bits in data input and data output [Port]s. */
    var bitWidth: BitWidth = DEF_BIT_WIDTH
        set(value) {
            if (field != value) {
                field = value
                commonPort.bitWidth = value
                branchPorts.forEach { it.bitWidth = value }
                stateChanged()
            }
        }

    /**
     * The number of input selector bits.
     * Use [PortCount] instead of [Int] to take advantage of existing bean editors.
     * The number of numbered data [Port]s is 2 to the power of [selectorBitsCount].
     */
    var selectorBitsCount: PortCount = DEF_SELECTOR_BITS_COUNT
        set(value) {
            if (field != value) {
                require(value.count > 0) { "At least one selector bit is required" }
                field = value
                createBranchPorts()
            }
        }

    /** When enabled, an inactive E puts all outputs at high impedance. */
    var useEnablePort: Boolean = DEF_USE_ENABLE_PORT
        set(value) {
            if (field != value) {
                field = value
                if (commonPortType == OUTPUT) {
                    commonPort.customCanBeUndefined = value
                } else {
                    branchPorts.forEach { it.customCanBeUndefined = value }
                }
                stateChanged()
            }
        }

    /** Defines the [Logic] of the [enable] [Port]. */
    var enableLogic: Logic = DEF_ENABLE_LOGIC
        set(value) {
            if (field != value) {
                field = value
                enable.logic = value
                enable.name = enableName
                stateChanged()
            }
        }

    val selector: DigitalPort get() = getPort<DigitalSignal>(1) as DigitalPort
    val enable: DigitalPort get() = getPort<DigitalSignal>(2) as DigitalPort
    val commonPort: DigitalPort get() = getPort<DigitalSignal>(3) as DigitalPort

    private val _branchPorts = mutableListOf<DigitalPort>()
    val branchPorts: List<DigitalPort> get() = _branchPorts

    /** Numbered port routed by the last calculation, including the resolved value of floating controls. */
    var selectedPort: DigitalPort? = null
        private set

    /** ---- Life cycle */

    init {
        propagationDelay = LongValueImpl(60)

        // Selection
        addPort(DigitalPortImpl(
            INPUT,
            "S",
            description = TranslatableText(Translations.getString("$baseKey.selector.desc")),
        ))

        // Enable
        addPort(DigitalPortImpl(
            INPUT,
            enableName,
            enableLogic,
            description = TranslatableText(Translations.getString("$baseKey.enable.desc")),
        ))

        val isInput = commonPortType == INPUT
        val descriptionKey = if (isInput) "input" else "output"
        addPort(DigitalPortImpl(
            commonPortType,
            if (isInput) "I" else "O",
            canBeUndefined = !isInput && useEnablePort,
            description = TranslatableText(Translations.getString("$baseKey.$descriptionKey.desc")),
        ))

        createBranchPorts()
    }

    /** --- [GraphElement] */

    override val type: String get() = Translations.getString("$baseKey.name")
    override val typeDesc: String get() = Translations.getString("$baseKey.desc")

    override fun executionInitialize(signalHandler: SignalHandler) {
        selectedPort = null
        super.executionInitialize(signalHandler)
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("bitWidth")?.let { bitWidth = BitWidth.withName(it) }
        reader.readOptionalString("selectorBits")?.let { selectorBitsCount = PortCount.withName(it) }
        reader.readOptionalBoolean("useEnablePort")?.let { useEnablePort = it }
        reader.readOptionalString("enableLogic")?.let { enableLogic = Logic.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (bitWidth != DEF_BIT_WIDTH) {
            writer.writeString("bitWidth", bitWidth.customName)
        }
        if (selectorBitsCount != DEF_SELECTOR_BITS_COUNT) {
            writer.writeString("selectorBits", selectorBitsCount.customName)
        }
        writer.writeNonDefaultBoolean("useEnablePort", DEF_USE_ENABLE_PORT, useEnablePort)
        if (enableLogic != DEF_ENABLE_LOGIC) {
            writer.writeString("enableLogic", enableLogic.customName)
        }
    }

    /** ---- [AbstractPlexer] */

    private fun createBranchPorts() {
        selectedPort = null
        selector.bitWidth = BitWidth.of(selectorBitsCount.count)
        _branchPorts.clear()
        removeLastPorts(3)

        val outputs = commonPortType == INPUT
        for (i in 0 until (1 shl selectorBitsCount.count)) {
            val port = DigitalPortImpl(
                if (outputs) OUTPUT else INPUT,
                if (outputs) "O$i" else "I$i",
                bitWidth = bitWidth,
                canBeUndefined = outputs && useEnablePort,
            )
            addPort(port)
            _branchPorts.add(port)
        }

        stateChanged(reason = portsChanged)
    }

    protected abstract fun writeOutputs(signal: DigitalSignal, signalHandler: SignalHandler)

    private fun selectedSignal(data: GraphActorData): DigitalSignal {
        selectedPort = null
        if (useEnablePort) {
            val control = effectiveGateInputBit(data.getSignal<DigitalSignal>(enable.portId)!!.lsb)
            if (control == Bit.Error) return DigitalSignalFactory.error(bitWidth)
            if (!enableLogic.evaluate(control.isSet)) return DigitalSignalFactory.undefined(bitWidth)
        }

        val index = effectiveGateInputWord(data.getSignal(selector.portId)!!).toInt()
            ?: return DigitalSignalFactory.error(bitWidth)
        val branch = branchPorts[index]
        selectedPort = branch
        val input = if (commonPortType == INPUT) commonPort else branch
        val signal = data.getSignal<DigitalSignal>(input.portId)!!
        if (!signal.isFullyUndefined) return effectiveGateInputWord(signal)

        // Preserve Z when every data input is floating. A demultiplexer has only one.
        val allFloating = commonPortType == INPUT ||
            branchPorts.all { data.getSignal<DigitalSignal>(it.portId)!!.isFullyUndefined }
        return if (allFloating) signal else effectiveGateInputWord(signal)
    }

    private val enableName: String get() =
        when (enableLogic) {
            Logic.POSITIVE -> "E"
            Logic.NEGATIVE -> "!E"
        }
}
