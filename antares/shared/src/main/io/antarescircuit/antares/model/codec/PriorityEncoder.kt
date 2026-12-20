package io.antarescircuit.antares.model.codec

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.PortCount.FOUR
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
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class PriorityEncoder : CalculatingVertice(CALCULATOR) {

    companion object {
        const val BASE_KEY = "antares.priorityEncoder"
        val INPUT_BITS = 1..16

        private val CALCULATOR = object : VerticeCalculator<PriorityEncoder> {
            override fun calculate(vertice: PriorityEncoder, data: GraphActorData, signalHandler: SignalHandler) {
                vertice.encode(data, signalHandler)
            }
        }
    }

    var inputBitsCount: PortCount = FOUR
        set(value) {
            require(value.count in INPUT_BITS)
            if (field != value) {
                field = value
                createPorts()
            }
        }

    var combineInputBits = false
        set(value) {
            if (field != value) {
                field = value
                createPorts()
            }
        }

    var useEnablePort = false
        set(value) {
            if (field != value) {
                field = value
                output.customCanBeUndefined = value
                stateChanged()
            }
        }

    var enableLogic = Logic.POSITIVE
        set(value) {
            if (field != value) {
                field = value
                enable.logic = value
                enable.name = if (value == Logic.POSITIVE) "EN" else "!(EN)"
                stateChanged()
            }
        }

    val enable: DigitalPort = DigitalPortImpl(
        INPUT, "EN",
        description = TranslatableText(Translations.getString("$BASE_KEY.enable.desc")),
    )
    val output = DigitalPortImpl(
        OUTPUT, "O",
        description = TranslatableText(Translations.getString("$BASE_KEY.output.desc")),
        canBeUndefined = useEnablePort,
    )
    val valid: DigitalPort = DigitalPortImpl(
        OUTPUT, "V",
        description = TranslatableText(Translations.getString("$BASE_KEY.valid.desc")),
    )
    lateinit var inputPorts: List<DigitalPort>
        private set

    init {
        propagationDelay = LongValueImpl(60)
        addPort(enable)
        addPort(output)
        addPort(valid)
        createPorts()
    }

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    private fun createPorts() {
        removeLastPorts(3)
        val bits = inputBitsCount.count
        inputPorts = if (combineInputBits) {
            listOf(DigitalPortImpl(INPUT, "I", bitWidth = BitWidth.of(bits)))
        } else {
            List(bits) { DigitalPortImpl(INPUT, it.toString()) }
        }
        inputPorts.forEach { addPort(it) }
        output.bitWidth = BitWidth.smallest((bits - 1).toULong())!!
        stateChanged()
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    private fun encode(data: GraphActorData, handler: SignalHandler) {
        fun drive(index: DigitalSignal, isValid: DigitalSignal) {
            output.setOutgoingSignalBuffered(index, handler)
            valid.setOutgoingSignalBuffered(isValid, handler)
        }

        val width = output.bitWidth
        fun error() = drive(DigitalSignalFactory.error(width), DigitalSignalFactory.error(BW_1))

        if (useEnablePort) {
            val control = effectiveGateInputBit(data.getSignal<DigitalSignal>(enable.portId)!!.lsb)
            if (control == Bit.Error) return error()
            if (!enableLogic.evaluate(control.isSet)) {
                return drive(DigitalSignalFactory.undefined(width), DigitalSignalFactory.of(false))
            }
        }

        var inputs = 0
        inputPorts.forEachIndexed { index, port ->
            val value = effectiveGateInputWord(data.getSignal(port.portId)!!).toInt() ?: return error()
            inputs = inputs or (value shl index)
        }
        val highest = if (inputs == 0) 0 else Int.SIZE_BITS - 1 - inputs.countLeadingZeroBits()
        drive(DigitalSignalFactory.of(width, highest.toLong()), DigitalSignalFactory.of(inputs != 0))
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("inputBits")?.let { inputBitsCount = PortCount.withName(it) }
        reader.readOptionalBoolean("combineInputBits")?.let { combineInputBits = it }
        reader.readOptionalBoolean("useEnablePort")?.let { useEnablePort = it }
        reader.readOptionalString("enableLogic")?.let { enableLogic = Logic.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (inputBitsCount != FOUR) writer.writeString("inputBits", inputBitsCount.customName)
        writer.writeNonDefaultBoolean("combineInputBits", false, combineInputBits)
        writer.writeNonDefaultBoolean("useEnablePort", false, useEnablePort)
        if (enableLogic != Logic.POSITIVE) writer.writeString("enableLogic", enableLogic.customName)
    }
}
