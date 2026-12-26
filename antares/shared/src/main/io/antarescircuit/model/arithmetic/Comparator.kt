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

class Comparator(
    bitWidth: BitWidth = BitWidth.BW_8,
    signedOperation: Boolean = DEF_SIGNED_OPERATION,
) : CalculatingVertice(Calculator), TwoInputArithmeticComponent {

    companion object {

        const val BASE_KEY = "library.element.Comparator"

        private const val DEF_SIGNED_OPERATION = false

        private object Calculator : VerticeCalculator<Comparator> {

            override fun calculate(vertice: Comparator, data: GraphActorData, signalHandler: SignalHandler) {
                val a = effectiveGateInputWord(data.getSignal(vertice.inputA.portId)!!)
                val b = effectiveGateInputWord(data.getSignal(vertice.inputB.portId)!!)
                with(vertice) {
                    if (a.hasError || b.hasError) {
                        val error = DigitalSignalFactory.error(BitWidth.BW_1)
                        outputGreater.setOutgoingSignalBuffered(error, signalHandler)
                        outputEqual.setOutgoingSignalBuffered(error, signalHandler)
                        outputSmaller.setOutgoingSignalBuffered(error, signalHandler)
                        return
                    }

                    val order = if (signedOperation) {
                        a.getSignedValue().compareTo(b.getSignedValue())
                    } else {
                        a.getValue().compareTo(b.getValue())
                    }
                    setOutput(outputGreater, signalHandler, order > 0)
                    setOutput(outputEqual, signalHandler, order == 0)
                    setOutput(outputSmaller, signalHandler, order < 0)
                }
            }
        }
    }

    override var bitWidth: BitWidth = bitWidth
        set(value) {
            if (field != value) {
                field = value
                inputA.bitWidth = value
                inputB.bitWidth = value
                stateChanged()
            }
        }

    var signedOperation: Boolean = signedOperation
        set(value) {
            if (field != value) {
                field = value
                stateChanged()
            }
        }

    val inputsConnected: Boolean get() = inputA.isConnected || inputB.isConnected
    val outputGreater: DigitalPort get() = getPort<DigitalSignal>(3) as DigitalPort
    val outputEqual: DigitalPort get() = getPort<DigitalSignal>(4) as DigitalPort
    val outputSmaller: DigitalPort get() = getPort<DigitalSignal>(5) as DigitalPort

    /** ---- [Life cycle] */

    init {
        propagationDelay = LongValueImpl(110)
        createPorts()
    }

    private fun createPorts() {
        fun port(type: PortType, name: String, width: BitWidth) {
            addPort(DigitalPortImpl(
                type, name, bitWidth = width,
                description = TranslatableText(Translations.getString("$BASE_KEY.$name.desc")),
            ))
        }
        port(PortType.INPUT, "A", bitWidth)
        port(PortType.INPUT, "B", bitWidth)
        port(PortType.OUTPUT, ">", BitWidth.BW_1)
        port(PortType.OUTPUT, "=", BitWidth.BW_1)
        port(PortType.OUTPUT, "<", BitWidth.BW_1)
    }

    /** ---- [GraphElement] */

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    override fun graphParamsChanged(graph: Graph) {
        super.graphParamsChanged(graph)
        (bitWidth as? BitWidthExpression)?.evaluateIn(graph)?.let { bitWidth = it }
    }

    override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
        if (inputsConnected || (portId != inputA.portId && portId != inputB.portId)) {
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
        reader.readOptionalBoolean("signed")?.let { signedOperation = it }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        bitWidth.write("bitWidth", writer)
        writer.writeNonDefaultBoolean("signed", DEF_SIGNED_OPERATION, signedOperation)
    }

    /** ---- [Comparator] */

    private fun setOutput(port: DigitalPort, signalHandler: SignalHandler, value: Boolean) {
        port.setOutgoingSignalBuffered(DigitalSignalFactory.of(value), signalHandler)
    }
}
