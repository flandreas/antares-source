package io.antarescircuit.antares.model.codec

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
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class Decoder : CalculatingVertice(CALCULATOR) {

    companion object {
        const val BASE_KEY = "antares.decoder"
        val SELECT_BITS = 1..6

        private val CALCULATOR = object : VerticeCalculator<Decoder> {
            override fun calculate(vertice: Decoder, data: GraphActorData, signalHandler: SignalHandler) {
                vertice.decode(data, signalHandler)
            }
        }
    }

    var selectorBitsCount: PortCount = TWO
        set(value) {
            require(value.count in SELECT_BITS)
            if (field != value) {
                field = value
                createPorts()
            }
        }

    var combineSelectBits = false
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
                updateOutputMode()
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

    var triStateOutputs = false
        set(value) {
            if (field != value) {
                field = value
                updateOutputMode()
            }
        }

    val enable: DigitalPort = DigitalPortImpl(
        INPUT, "EN",
        description = TranslatableText(Translations.getString("$BASE_KEY.enable.desc")),
    )
    lateinit var selectPorts: List<DigitalPort>
        private set
    lateinit var outputPorts: List<DigitalPort>
        private set

    init {
        propagationDelay = LongValueImpl(60)
        addPort(enable)
        createPorts()
    }

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    private fun createPorts() {
        removeLastPorts(1)
        val bits = selectorBitsCount.count
        selectPorts = if (combineSelectBits) {
            listOf(
                DigitalPortImpl(
                    INPUT, "S",
                    description = TranslatableText(Translations.getString("$BASE_KEY.selectBus.desc")),
                    bitWidth = BitWidth.of(bits),
                ),
            )
        } else {
            List(bits) {
                DigitalPortImpl(
                    INPUT, "S$it",
                    description = TranslatableText(Translations.getString("$BASE_KEY.selectBit.desc", it)),
                )
            }
        }
        selectPorts.forEach { addPort(it) }
        outputPorts = List(1 shl bits) {
            DigitalPortImpl(
                OUTPUT, it.toString(),
                description = TranslatableText(Translations.getString("$BASE_KEY.output.desc", it)),
                canBeUndefined = useEnablePort && triStateOutputs,
            )
        }
        outputPorts.forEach { addPort(it) }
        stateChanged()
    }

    private fun updateOutputMode() {
        outputPorts.forEach { it.customCanBeUndefined = useEnablePort && triStateOutputs }
        stateChanged()
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    private fun decode(data: GraphActorData, handler: SignalHandler) {
        fun driveAll(signal: DigitalSignal) {
            outputPorts.forEach { it.setOutgoingSignalBuffered(signal, handler) }
        }

        if (useEnablePort) {
            val control = effectiveGateInputBit(data.getSignal<DigitalSignal>(enable.portId)!!.lsb)
            if (control == Bit.Error) return driveAll(DigitalSignalFactory.error(BW_1))
            if (!enableLogic.evaluate(control.isSet)) {
                return driveAll(if (triStateOutputs) DigitalSignalFactory.undefined(BW_1) else DigitalSignalFactory.of(false))
            }
        }

        // S0 is the least significant bit. A combined S already contains the whole address.
        var address = 0
        selectPorts.forEachIndexed { index, port ->
            val value = effectiveGateInputWord(data.getSignal(port.portId)!!).toInt()
                ?: return driveAll(DigitalSignalFactory.error(BW_1))
            address = address or (value shl index)
        }
        outputPorts.forEachIndexed { index, port ->
            port.setOutgoingSignalBuffered(DigitalSignalFactory.of(index == address), handler)
        }
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("selectorBits")?.let { selectorBitsCount = PortCount.withName(it) }
        reader.readOptionalBoolean("combineSelectBits")?.let { combineSelectBits = it }
        reader.readOptionalBoolean("useEnablePort")?.let { useEnablePort = it }
        reader.readOptionalString("enableLogic")?.let { enableLogic = Logic.withName(it) }
        reader.readOptionalBoolean("triStateOutputs")?.let { triStateOutputs = it }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (selectorBitsCount != TWO) writer.writeString("selectorBits", selectorBitsCount.customName)
        writer.writeNonDefaultBoolean("combineSelectBits", false, combineSelectBits)
        writer.writeNonDefaultBoolean("useEnablePort", false, useEnablePort)
        if (enableLogic != Logic.POSITIVE) writer.writeString("enableLogic", enableLogic.customName)
        writer.writeNonDefaultBoolean("triStateOutputs", false, triStateOutputs)
    }
}
