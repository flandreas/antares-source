package io.antarescircuit.antares.model.register

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.antares.model.OutputAnnotation
import io.antarescircuit.antares.model.OutputAnnotation.MASTER_SLAVE
import io.antarescircuit.antares.model.OutputAnnotation.NONE
import io.antarescircuit.antares.model.OutputAnnotation.TRI_STATE
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.gate.effectiveGateInputBit
import io.antarescircuit.antares.model.gate.effectiveGateInputWord
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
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

class Register : CalculatingVertice(CALCULATOR) {

    companion object {
        const val BASE_KEY = "antares.register"

        private const val DATA_INPUT_BASE_KEY = "$BASE_KEY.dataInput"
        private const val DATA_OUTPUT_BASE_KEY = "$BASE_KEY.dataOutput"

        private const val CLOCK_BASE_KEY = "$BASE_KEY.clock"
        const val CLOCK_LOGIC_KEY = "$CLOCK_BASE_KEY.logic"

        private const val WRITE_ENABLE_BASE_KEY = "$BASE_KEY.writeEnable"
        const val WRITE_ENABLE_LOGIC_KEY = "$WRITE_ENABLE_BASE_KEY.logic"

        private const val OUTPUT_ENABLE_BASE_KEY = "$BASE_KEY.outputEnable"
        const val OUTPUT_ENABLE_LOGIC_KEY = "$OUTPUT_ENABLE_BASE_KEY.logic"

        private const val CLEAR_BASE_KEY = "$BASE_KEY.clear"
        const val CLEAR_LOGIC_KEY = "$CLEAR_BASE_KEY.logic"

        const val USE_OUTPUT_ENABLE_KEY = "$BASE_KEY.useOutputEnable"

        const val MASTER_SLAVE_KEY = "$BASE_KEY.masterSlave"

        private const val CLOCK_NAME = "C"
        private const val CLOCK_NEG_NAME = "!C"

        private const val WRITE_ENABLE_NAME = "WE"
        private const val WRITE_ENABLE_NEG_NAME = "!(WE)"
        private val DEF_WRITE_ENABLE_LOGIC = NEGATIVE

        private const val OUTPUT_ENABLE_NAME = "OE"
        private const val OUTPUT_ENABLE_NEG_NAME = "!(OE)"
        private val DEF_OUTPUT_ENABLE_LOGIC = NEGATIVE

        private const val CLEAR_NAME = "CLR"
        private const val CLEAR_NEG_NAME = "!(CLR)"

        private val CALCULATOR = object : VerticeCalculator<Register> {

            override fun calculate(vertice: Register, data: GraphActorData, signalHandler: SignalHandler) {
                if (vertice.isAsserted(vertice.clear, data)) {
                    vertice.reset()
                } else if (!signalHandler.isInitializationEvent && data.changedPort === vertice.clock) {
                    vertice.onClockEdge(data)
                }
                vertice.updateOutput(data, signalHandler)
            }
        }
    }

    var bitWidth: BitWidth = BitWidth.BW_8
        set(value) {
            if (field != value) {
                field = value
                dataInput.bitWidth = value
                dataOutput.bitWidth = value
                reset()
                stateChanged()
            }
        }

    var storedValue = DigitalSignalFactory.falseValue(bitWidth)
        private set

    private var pendingValue: DigitalSignal? = null

    var clockLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                clock.logic = value
                clock.name = clockName
                stateChanged()
            }
        }

    var writeEnableLogic: Logic = DEF_WRITE_ENABLE_LOGIC
        set(value) {
            if (field != value) {
                field = value
                writeEnable.logic = value
                writeEnable.name = writeEnableName
                stateChanged()
            }
        }

    var outputEnableLogic: Logic = DEF_OUTPUT_ENABLE_LOGIC
        set(value) {
            if (field != value) {
                field = value
                outputEnable.logic = value
                outputEnable.name = outputEnableName
                stateChanged()
            }
        }

    var clearLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                clear.logic = value
                clear.name = clearName
                stateChanged()
            }
        }

    /**
     * If set, [dataOutput] outputs the stored value if [outputEnable] is asserted according to [outputEnableLogic],
     * else [dataOutput] is set to "undefined" (high impedance).
     */
    var useOutputEnable: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                dataOutput.customCanBeUndefined = value
                updateOutputAnnotation()
                stateChanged()
            }
        }

    var masterSlave: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                pendingValue = null
                dataOutput.outputAnnotation = OutputAnnotation.ofMasterSlave(value)
                updateOutputAnnotation()
                stateChanged()
            }
        }

    val dataInput: DigitalPort get() = getPort<DigitalSignal>(1) as DigitalPort
    val dataOutput: DigitalPort get() = getPort<DigitalSignal>(2) as DigitalPort
    val clock: DigitalPort get() = getPort<DigitalSignal>(3) as DigitalPort
    val writeEnable: DigitalPort get() = getPort<DigitalSignal>(4) as DigitalPort
    val outputEnable: DigitalPort get() = getPort<DigitalSignal>(5) as DigitalPort
    val clear: DigitalPort get() = getPort<DigitalSignal>(6) as DigitalPort

    /** ---- Life cycle */

    init {
        propagationDelay = LongValueImpl(110)

        // Port names are not translated, as they can be referenced by DSL scripts

        // Data input
        addPort(DigitalPortImpl(
            INPUT,
            "D",
            bitWidth = bitWidth,
            description = TranslatableText(Translations.getString("$DATA_INPUT_BASE_KEY.desc"))
        ))

        // Data output
        addPort(DigitalPortImpl(
            OUTPUT,
            "O",
            bitWidth = bitWidth,
            description = TranslatableText(Translations.getString("$DATA_OUTPUT_BASE_KEY.desc"))
        ))

        // Clock
        addPort(DigitalPortImpl(
            INPUT,
            clockName,
            clockLogic,
            Trigger.EDGE,
            description = TranslatableText(Translations.getString("$CLOCK_BASE_KEY.desc"))
        ))

        // Write enable
        addPort(DigitalPortImpl(
            INPUT,
            writeEnableName,
            writeEnableLogic,
            description = TranslatableText(Translations.getString("$WRITE_ENABLE_BASE_KEY.desc"))
        ))

        // Output enable
        addPort(DigitalPortImpl(
            INPUT,
            outputEnableName,
            outputEnableLogic,
            description = TranslatableText(Translations.getString("$OUTPUT_ENABLE_BASE_KEY.desc"))
        ))

        // Clear
        addPort(DigitalPortImpl(
            INPUT,
            clearName,
            clearLogic,
            description = TranslatableText(Translations.getString("$CLEAR_BASE_KEY.desc"))
        ))
    }

    /** --- [GraphElement] */

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        if (reader.hasAttribute("bitWidth")) {
            bitWidth = BitWidth.read("bitWidth", reader)
        }
        reader.readOptionalString("clockLogic")?.let { clockLogic = Logic.withName(it) }
        reader.readOptionalString("inputEnableLogic")?.let { writeEnableLogic = Logic.withName(it) }
        reader.readOptionalString("outputEnableLogic")?.let { outputEnableLogic = Logic.withName(it) }
        reader.readOptionalString("clearLogic")?.let { clearLogic = Logic.withName(it) }
        reader.readOptionalBoolean("useOutputEnable")?.let { useOutputEnable = it }
        reader.readOptionalBoolean("masterSlave")?.let { masterSlave = it }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        bitWidth.write("bitWidth", writer)
        if (clockLogic != POSITIVE) {
            writer.writeString("clockLogic", clockLogic.customName)
        }
        if (writeEnableLogic != DEF_WRITE_ENABLE_LOGIC) {
            writer.writeString("inputEnableLogic", writeEnableLogic.customName)
        }
        if (outputEnableLogic != DEF_OUTPUT_ENABLE_LOGIC) {
            writer.writeString("outputEnableLogic", outputEnableLogic.customName)
        }
        if (clearLogic != POSITIVE) {
            writer.writeString("clearLogic", clearLogic.customName)
        }
        if (useOutputEnable) {
            writer.writeBoolean("useOutputEnable", true)
        }
        if (masterSlave) {
            writer.writeBoolean("masterSlave", true)
        }
    }

    override fun executionInitialize(signalHandler: SignalHandler) {
        super.executionInitialize(signalHandler)
        reset()
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        val data = createActorData(null)
        updateOutput(data, signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value, data)
    }

    override fun createActorData(inputPort: InputPort<*>?, force: Boolean, signal: Any?): GraphActorData =
        if (inputPort === clock || inputPort === clear || (useOutputEnable && inputPort === outputEnable)) {
            SampledGraphActorData(inputPort, getInputs(), force)
        } else {
            super.createActorData(inputPort, force, signal)
        }

    /** ---- [Register] */

    private fun reset() {
        storedValue = DigitalSignalFactory.falseValue(bitWidth)
        pendingValue = null
    }

    private fun isAsserted(port: DigitalPort, data: GraphActorData): Boolean =
        port.logic.evaluate(effectiveGateInputBit(data.getSignal<DigitalSignal>(port.portId)!!.bitAt(0)).isSet)

    private fun onClockEdge(data: GraphActorData) {
        if (!isAsserted(clock, data)) {
            pendingValue?.let { storedValue = it }
            pendingValue = null
            return
        }
        if (!isAsserted(writeEnable, data)) {
            return
        }
        val value = effectiveGateInputWord(data.getSignal(dataInput.portId)!!)
        if (masterSlave) {
            pendingValue = value
        } else {
            storedValue = value
        }
    }

    private fun updateOutput(data: GraphActorData, signalHandler: SignalHandler) {
        val output = if (useOutputEnable && !isAsserted(outputEnable, data)) {
            DigitalSignalFactory.undefined(bitWidth)
        } else {
            storedValue
        }
        dataOutput.setOutgoingSignalBuffered(output, signalHandler)
    }

    private fun updateOutputAnnotation() {
        dataOutput.outputAnnotation =
            if (masterSlave) {
                MASTER_SLAVE
            } else if (useOutputEnable) {
                TRI_STATE
            } else {
                NONE
            }
    }

    private val clockName: String get() =
        when (clockLogic) {
            POSITIVE -> CLOCK_NAME
            NEGATIVE -> CLOCK_NEG_NAME
        }

    private val writeEnableName: String get() =
        when (writeEnableLogic) {
            POSITIVE -> WRITE_ENABLE_NAME
            NEGATIVE -> WRITE_ENABLE_NEG_NAME
        }

    private val outputEnableName: String get() =
        when (outputEnableLogic) {
            POSITIVE -> OUTPUT_ENABLE_NAME
            NEGATIVE -> OUTPUT_ENABLE_NEG_NAME
        }

    private val clearName: String get() =
        when (clearLogic) {
            POSITIVE -> CLEAR_NAME
            NEGATIVE -> CLEAR_NEG_NAME
        }
}
