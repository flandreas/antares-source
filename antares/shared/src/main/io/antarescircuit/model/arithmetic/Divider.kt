package io.antarescircuit.model.arithmetic

import io.antarescircuit.antares.model.gate.AbstractLogicGate
import io.antarescircuit.antares.model.gate.effectiveGateInputWord
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.DECIMAL
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.SIGNED
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.dsl.DslError
import io.antarescircuit.jabbah.base.parser.TextLocation
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class Divider(bitWidth: BitWidth = BitWidth.BW_8) : CalculatingVertice(Calculator), DualOutputArithmeticComponent {

    companion object {
        const val BASE_KEY = "library.element.Divider"
        const val MAX_WIDTH = BitWidth.MAX / 2
    }

    private object Calculator : VerticeCalculator<Divider> {
        override fun calculate(vertice: Divider, data: GraphActorData, signalHandler: SignalHandler) {
            fun value(port: DigitalPort) = effectiveGateInputWord(data.getSignal(port.portId)!!).toLong()

            with(vertice) {
                val a = value(inputA)
                val b = value(inputB)
                // Pass each word through even when HI is nonzero or has not settled yet.
                if (b == 0UL) {
                    output(a, 0UL, signalHandler)
                    return
                }
                val high = if (useHighDividend) value(highDividend) else 0UL
                if (a == null || b == null || high == null) {
                    output(null, null, signalHandler)
                    return
                }

                val n = bitWidth.width
                val dividend = (high shl n) or a
                if (signedOperation) {
                    val x = signExtend(dividend, if (useHighDividend) 2 * n else n)
                    val y = signExtend(b, n)
                    val q = x / y
                    val limit = 1L shl (n - 1)
                    val fits = q >= -limit && q < limit
                    output(if (fits) q.toULong() else null, (x % y).toULong(), signalHandler)
                } else {
                    val q = dividend / b
                    output(q.takeIf { it <= bitWidth.maxValue }, dividend % b, signalHandler)
                }
            }
        }

        private fun signExtend(value: ULong, width: Int): Long {
            val shift = Long.SIZE_BITS - width
            return (value.toLong() shl shift) shr shift
        }
    }

    private fun output(q: ULong?, r: ULong?, signalHandler: SignalHandler) {
        fun signal(value: ULong?) = if (value == null) {
            DigitalSignalFactory.error(bitWidth)
        } else {
            DigitalSignalFactory.of(bitWidth, value and bitWidth.maxValue)
        }
        quotient.setOutgoingSignalBuffered(signal(q), signalHandler)
        remainder.setOutgoingSignalBuffered(signal(r), signalHandler)
    }

    val highDividend: DigitalPort get() = secondaryInput
    val remainder: DigitalPort get() = secondaryOutput
    val quotient: DigitalPort get() = resultPort

    override var bitWidth: BitWidth = bitWidth
        set(value) {
            require(value.width <= MAX_WIDTH) { Translations.getString("$BASE_KEY.widthError") }
            if (field != value) {
                field = value
                inputA.bitWidth = value
                inputB.bitWidth = value
                highDividend.bitWidth = value
                remainder.bitWidth = value
                quotient.bitWidth = value
                stateChanged()
            }
        }

    var signedOperation: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                updateRepresentation()
                stateChanged()
            }
        }

    var useHighDividend: Boolean = false
        set(value) {
            if (field != value) {
                require(value || !highDividend.isConnected)
                field = value
                stateChanged()
            }
        }

    init {
        require(bitWidth.width <= MAX_WIDTH) { Translations.getString("$BASE_KEY.widthError") }
        propagationDelay = AbstractLogicGate.DEFAULT_PROPAGATION_DELAY
        fun pin(type: PortType, name: String, width: BitWidth) {
            addPort(DigitalPortImpl(
                type, name, bitWidth = width,
                description = TranslatableText(Translations.getString("$BASE_KEY.$name.desc")),
            ))
        }
        pin(INPUT, "A", bitWidth)
        pin(INPUT, "B", bitWidth)
        pin(INPUT, "HI", bitWidth)
        pin(OUTPUT, "Q", bitWidth)
        pin(OUTPUT, "R", bitWidth)
        updateRepresentation()
    }

    private fun updateRepresentation() {
        val representation = if (signedOperation) SIGNED else DECIMAL
        quotient.signalRepresentation = representation
        remainder.signalRepresentation = representation
    }

    override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
        if (isConnected || bitWidth.width > MAX_WIDTH) return false
        when (portId) {
            inputA.portId, inputB.portId, quotient.portId, remainder.portId -> Unit
            highDividend.portId -> if (!useHighDividend) return false
            else -> return false
        }
        this.bitWidth = bitWidth
        return true
    }

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    override fun graphParamsChanged(graph: Graph) {
        super.graphParamsChanged(graph)
        val width = (bitWidth as? BitWidthExpression)?.evaluateIn(graph) ?: return
        if (width.width > MAX_WIDTH) {
            throw DslError(TextLocation.UNDEFINED, Translations.getString("$BASE_KEY.widthError"))
        }
        bitWidth = width
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        bitWidth = BitWidth.read("bitWidth", reader)
        signedOperation = reader.readOptionalBoolean("signedOperation") ?: false
        useHighDividend = reader.readOptionalBoolean("useHighDividend") ?: false
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        bitWidth.write("bitWidth", writer)
        if (signedOperation) writer.writeBoolean("signedOperation", true)
        if (useHighDividend) writer.writeBoolean("useHighDividend", true)
    }
}
