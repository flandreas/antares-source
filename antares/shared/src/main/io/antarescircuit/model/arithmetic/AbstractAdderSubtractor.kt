package io.antarescircuit.model.arithmetic

import io.antarescircuit.antares.model.gate.AbstractLogicGate
import io.antarescircuit.antares.model.gate.effectiveGateInputWord
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.model.vertice.AdjustableBitWidth
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphElement
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

abstract class AbstractAdderSubtractor(
    bitWidth: BitWidth,
    private val baseKey: String,
    private val resultName: String,
) : CalculatingVertice(Calculator), DualOutputArithmeticComponent {

    protected abstract fun calculateResult(a: ULong, b: ULong, ci: ULong): ULong
    protected abstract fun calculateCarryOut(a: ULong, b: ULong, ci: ULong): Boolean

    private object Calculator : VerticeCalculator<AbstractAdderSubtractor> {
        override fun calculate(vertice: AbstractAdderSubtractor, data: GraphActorData, signalHandler: SignalHandler) {
            fun value(port: DigitalPort) = effectiveGateInputWord(data.getSignal(port.portId)!!).toLong()

            with(vertice) {
                val a = value(inputA)
                val b = value(inputB)
                val ci = value(carryIn)
                if (a == null || b == null || ci == null) {
                    resultPort.setOutgoingSignalBuffered(DigitalSignalFactory.error(bitWidth), signalHandler)
                    carryOut.setOutgoingSignalBuffered(DigitalSignalFactory.error(BitWidth.BW_1), signalHandler)
                    return
                }

                val result = calculateResult(a, b, ci) and bitWidth.maxValue
                val carry = calculateCarryOut(a, b, ci)
                resultPort.setOutgoingSignalBuffered(DigitalSignalFactory.of(bitWidth, result), signalHandler)
                carryOut.setOutgoingSignalBuffered(DigitalSignalFactory.of(carry), signalHandler)
            }
        }
    }

    val carryIn: DigitalPort get() = secondaryInput
    val carryOut: DigitalPort get() = secondaryOutput

    override var bitWidth: BitWidth = bitWidth
        set(value) {
            if (field != value) {
                field = value
                inputA.bitWidth = value
                inputB.bitWidth = value
                resultPort.bitWidth = value
                stateChanged()
            }
        }

    val dataConnected: Boolean get() = inputA.isConnected || inputB.isConnected || resultPort.isConnected

    /** ---- Life cycle */

    init {
        propagationDelay = AbstractLogicGate.DEFAULT_PROPAGATION_DELAY
        createPins()
        resultPort.signalRepresentation = DigitalSignalRepresentation.SIGNED
    }

    private fun createPins() {
        fun pin(type: PortType, name: String, width: BitWidth) {
            addPort(DigitalPortImpl(
                type, name, bitWidth = width,
                description = TranslatableText(Translations.getString("$baseKey.$name.desc")),
            ))
        }
        pin(INPUT, "A", bitWidth)
        pin(INPUT, "B", bitWidth)
        pin(INPUT, "CI", BitWidth.BW_1)
        pin(OUTPUT, resultName, bitWidth)
        pin(OUTPUT, "CO", BitWidth.BW_1)
    }

    /** ---- [AdjustableBitWidth] */

    override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
        if (dataConnected || (portId != inputA.portId && portId != inputB.portId && portId != resultPort.portId)) {
            return false
        }
        this.bitWidth = bitWidth
        return true
    }

    /** ---- [GraphElement] */

    override val type: String get() = Translations.getString("$baseKey.name")
    override val typeDesc: String get() = Translations.getString("$baseKey.desc")

    override fun graphParamsChanged(graph: Graph) {
        super.graphParamsChanged(graph)
        (bitWidth as? BitWidthExpression)?.evaluateIn(graph)?.let { bitWidth = it }
    }

    /** ---- [Actor] */

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        bitWidth = BitWidth.read("bitWidth", reader)
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        bitWidth.write("bitWidth", writer)
    }
}
