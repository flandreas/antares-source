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

class Multiplier(bitWidth: BitWidth = BitWidth.BW_8) : CalculatingVertice(Calculator), DualOutputArithmeticComponent {

    companion object {
        const val BASE_KEY = "library.element.Multiplier"
        const val MAX_WIDTH = BitWidth.MAX / 2
    }

    private object Calculator : VerticeCalculator<Multiplier> {
        override fun calculate(vertice: Multiplier, data: GraphActorData, signalHandler: SignalHandler) {
            with(vertice) {
                fun operand(port: DigitalPort): ULong? {
                    val value = effectiveGateInputWord(data.getSignal(port.portId)!!).toLong() ?: return null
                    if (!signedOperation) return value
                    val shift = Long.SIZE_BITS - bitWidth.width
                    return ((value.toLong() shl shift) shr shift).toULong()
                }

                val a = operand(inputA)
                val b = operand(inputB)
                val ci = if (useCarryIn) operand(carryIn) else 0UL
                if (a == null || b == null || ci == null) {
                    product.setOutgoingSignalBuffered(DigitalSignalFactory.error(product.bitWidth), signalHandler)
                    if (splitProduct) {
                        carryOut.setOutgoingSignalBuffered(DigitalSignalFactory.error(bitWidth), signalHandler)
                    }
                    return
                }

                // The low 2n bits are exact for both unsigned and sign-extended operands.
                val result = a * b + ci
                val width = product.bitWidth
                product.setOutgoingSignalBuffered(DigitalSignalFactory.of(width, result and width.maxValue), signalHandler)
                if (splitProduct) {
                    val high = (result shr bitWidth.width) and bitWidth.maxValue
                    carryOut.setOutgoingSignalBuffered(DigitalSignalFactory.of(bitWidth, high), signalHandler)
                }
            }
        }
    }

    val carryIn: DigitalPort get() = secondaryInput
    val carryOut: DigitalPort get() = secondaryOutput
    val product: DigitalPort get() = resultPort

    override var bitWidth: BitWidth = bitWidth
        set(value) {
            require(value.width <= MAX_WIDTH) { Translations.getString("$BASE_KEY.widthError") }
            if (field != value) {
                field = value
                inputA.bitWidth = value
                inputB.bitWidth = value
                carryIn.bitWidth = value
                carryOut.bitWidth = value
                product.bitWidth = productWidth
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

    var splitProduct: Boolean = false
        set(value) {
            if (field != value) {
                require(!product.isConnected && !carryOut.isConnected)
                field = value
                product.bitWidth = productWidth
                updateRepresentation()
                stateChanged()
            }
        }

    var useCarryIn: Boolean = false
        set(value) {
            if (field != value) {
                require(value || !carryIn.isConnected)
                field = value
                stateChanged()
            }
        }

    private val productWidth: BitWidth get() = if (splitProduct) bitWidth else BitWidth.of(2 * bitWidth.width)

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
        pin(INPUT, "CI", bitWidth)
        pin(OUTPUT, "P", productWidth)
        pin(OUTPUT, "CO", bitWidth)
        updateRepresentation()
    }

    private fun updateRepresentation() {
        product.signalRepresentation = if (signedOperation && !splitProduct) SIGNED else DECIMAL
        carryOut.signalRepresentation = DECIMAL
    }

    override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
        if (isConnected) return false
        val width = when (portId) {
            inputA.portId, inputB.portId -> bitWidth
            carryIn.portId -> if (useCarryIn) bitWidth else return false
            carryOut.portId -> if (splitProduct) bitWidth else return false
            product.portId -> when {
                splitProduct -> bitWidth
                bitWidth.width % 2 != 0 -> return false
                else -> BitWidth.of(bitWidth.width / 2)
            }
            else -> return false
        }
        if (width.width > MAX_WIDTH) return false
        this.bitWidth = width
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
        splitProduct = reader.readOptionalBoolean("splitProduct") ?: false
        useCarryIn = reader.readOptionalBoolean("useCarryIn") ?: false
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        bitWidth.write("bitWidth", writer)
        if (signedOperation) writer.writeBoolean("signedOperation", true)
        if (splitProduct) writer.writeBoolean("splitProduct", true)
        if (useCarryIn) writer.writeBoolean("useCarryIn", true)
    }
}
