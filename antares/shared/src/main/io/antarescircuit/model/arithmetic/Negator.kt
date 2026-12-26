package io.antarescircuit.model.arithmetic

import io.antarescircuit.antares.model.gate.effectiveGateInputWord
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.GraphElement
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class Negator(bitWidth: BitWidth = BitWidth.BW_8) : CalculatingVertice(Calculator), ArithmeticComponent {

    companion object {
        const val BASE_KEY = "library.element.Negator"

        private object Calculator : VerticeCalculator<Negator> {
            override fun calculate(vertice: Negator, data: GraphActorData, signalHandler: SignalHandler) {
                val operand = effectiveGateInputWord(data.getSignal(vertice.input.portId)!!)
                val result = if (operand.hasError) {
                    DigitalSignalFactory.error(vertice.bitWidth)
                } else {
                    DigitalSignalFactory.of(vertice.bitWidth, -operand.getSignedValue())
                }
                vertice.output.setOutgoingSignalBuffered(result, signalHandler)
            }
        }
    }

    override var bitWidth: BitWidth = bitWidth
        set(value) {
            if (field != value) {
                field = value
                input.bitWidth = value
                output.bitWidth = value
                stateChanged()
            }
        }

    val input: DigitalPort get() = getPort<DigitalSignal>(1) as DigitalPort
    val output: DigitalPort get() = getPort<DigitalSignal>(2) as DigitalPort

    init {
        propagationDelay = LongValueImpl(110)
        addPort(DigitalPortImpl(
            PortType.INPUT, "Input", bitWidth = bitWidth,
            description = TranslatableText(Translations.getString("$BASE_KEY.Input.desc")),
        ))
        addPort(DigitalPortImpl(
            PortType.OUTPUT, "Output", bitWidth = bitWidth,
            description = TranslatableText(Translations.getString("$BASE_KEY.Output.desc")),
        ))
    }

    /** ---- [GraphElement] */

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    override fun graphParamsChanged(graph: Graph) {
        super.graphParamsChanged(graph)
        (bitWidth as? BitWidthExpression)?.evaluateIn(graph)?.let { bitWidth = it }
    }

    override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
        if (input.isConnected || output.isConnected || (portId != input.portId && portId != output.portId)) {
            return false
        }
        this.bitWidth = bitWidth
        return true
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
