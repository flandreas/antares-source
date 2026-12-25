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
import io.antarescircuit.jabbah.base.EnumProperty
import io.antarescircuit.jabbah.base.Translations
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

enum class ShiftDirection(override val customName: String) : EnumProperty<ShiftDirection> {
    LEFT("left"), RIGHT("right");

    override fun toString() = Translations.getString("${Shifter.BASE_KEY}.shiftDirection.$customName")
}

enum class ShiftMode(override val customName: String) : EnumProperty<ShiftMode> {
    LOGICAL("logical"), ROTATE("rotate"), ARITHMETIC("arithmetic");

    override fun toString() = Translations.getString("${Shifter.BASE_KEY}.mode.$customName")
}

class Shifter(bitWidth: BitWidth = BitWidth.BW_8) : CalculatingVertice(Calculator), ThreeInputArithmeticComponent {

    companion object {
        const val BASE_KEY = "library.element.Shifter"

        private fun distanceWidth(width: BitWidth) = BitWidth.smallest((width.width - 1).toULong())!!
    }

    private object Calculator : VerticeCalculator<Shifter> {
        override fun calculate(vertice: Shifter, data: GraphActorData, signalHandler: SignalHandler) {
            fun value(port: DigitalPort) = effectiveGateInputWord(data.getSignal(port.portId)!!).toLong()

            with(vertice) {
                val bits = value(inputA)
                val distance = value(inputB)?.toInt()
                val right = if (dynamicShiftDirection) {
                    value(directionInput)?.let { it == 1UL }
                } else {
                    shiftDirection == ShiftDirection.RIGHT
                }
                val result = if (bits == null || distance == null || right == null) {
                    DigitalSignalFactory.error(bitWidth)
                } else {
                    DigitalSignalFactory.of(bitWidth, shift(bits, distance, right) and bitWidth.maxValue)
                }
                resultPort.setOutgoingSignalBuffered(result, signalHandler)
            }
        }
    }

    private fun shift(bits: ULong, distance: Int, right: Boolean): ULong {
        val n = bitWidth.width
        if (mode == ShiftMode.ROTATE) {
            val left = (if (right) -distance else distance).mod(n)
            return (bits shl left) or (bits shr (n - left))
        }
        if (!right) return bits shl distance
        if (mode == ShiftMode.LOGICAL) return bits shr distance

        val sign = 1UL shl (n - 1)
        val extended = if (bits and sign == 0UL) bits else bits or bitWidth.maxValue.inv()
        return (extended.toLong() shr distance).toULong()
    }

    val directionInput: DigitalPort get() = secondaryInput

    override var bitWidth: BitWidth = bitWidth
        set(value) {
            if (field != value) {
                field = value
                inputA.bitWidth = value
                inputB.bitWidth = distanceWidth(value)
                resultPort.bitWidth = value
                stateChanged()
            }
        }

    var dynamicShiftDirection = false
        set(value) {
            if (field != value) {
                require(value || !directionInput.isConnected)
                field = value
                stateChanged()
            }
        }

    var shiftDirection = ShiftDirection.LEFT
        set(value) {
            if (field != value) {
                field = value
                stateChanged()
            }
        }

    var mode = ShiftMode.LOGICAL
        set(value) {
            if (field != value) {
                field = value
                resultPort.signalRepresentation = if (value == ShiftMode.ARITHMETIC) SIGNED else DECIMAL
                stateChanged()
            }
        }

    init {
        propagationDelay = AbstractLogicGate.DEFAULT_PROPAGATION_DELAY
        fun pin(type: PortType, name: String, width: BitWidth) {
            addPort(DigitalPortImpl(
                type, name, bitWidth = width,
                description = TranslatableText(Translations.getString("$BASE_KEY.$name.desc")),
            ))
        }
        pin(INPUT, "I", bitWidth)
        pin(INPUT, "W", distanceWidth(bitWidth))
        pin(INPUT, "D", BitWidth.BW_1)
        pin(OUTPUT, "O", bitWidth)
        resultPort.signalRepresentation = DECIMAL
    }

    override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
        if (isConnected || (portId != inputA.portId && portId != resultPort.portId)) return false
        this.bitWidth = bitWidth
        return true
    }

    override val type: String get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc: String get() = Translations.getString("$BASE_KEY.desc")

    override fun graphParamsChanged(graph: Graph) {
        super.graphParamsChanged(graph)
        (bitWidth as? BitWidthExpression)?.evaluateIn(graph)?.let { bitWidth = it }
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        bitWidth = BitWidth.read("bitWidth", reader)
        dynamicShiftDirection = reader.readOptionalBoolean("dynamicShiftDirection") ?: false
        val directionName = reader.readString("shiftDirection")
        shiftDirection = ShiftDirection.entries.first { it.customName == directionName }
        val modeName = reader.readString("mode")
        mode = ShiftMode.entries.first { it.customName == modeName }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        bitWidth.write("bitWidth", writer)
        if (dynamicShiftDirection) writer.writeBoolean("dynamicShiftDirection", true)
        writer.writeString("shiftDirection", shiftDirection.customName)
        writer.writeString("mode", mode.customName)
    }
}
