package io.antarescircuit.antares.model.register

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.gate.effectiveGateInputBit
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.model.SampledGraphActorData
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.PortType.INOUT
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class ShiftRegister(numberOfStages: Int = 4) : CalculatingVertice(CALCULATOR) {

    companion object {
        const val BASE_KEY = "library.element.ShiftRegister"
        val STAGE_RANGE = 2..16

        private val CALCULATOR = object : VerticeCalculator<ShiftRegister> {
            override fun calculate(vertice: ShiftRegister, data: GraphActorData, signalHandler: SignalHandler) {
                vertice.calculate(data, signalHandler)
            }
        }
    }

    override val type get() = Translations.getString("$BASE_KEY.name")
    override val typeDesc get() = Translations.getOptionalString("$BASE_KEY.desc")

    private fun pinText(key: String) = TranslatableText(Translations.getString("$BASE_KEY.pin.$key.desc"))

    private fun controlText(key: String, logic: Logic) = pinText("$key.${logic.customName}")

    val clockInput = DigitalPortImpl(INPUT, "CLK", trigger = Trigger.EDGE, description = controlText("clock", POSITIVE))
    val enableInput = DigitalPortImpl(INPUT, "!E", NEGATIVE, description = controlText("enable", NEGATIVE))
    val resetInput = DigitalPortImpl(INPUT, "R", description = controlText("reset", POSITIVE))
    val serialLeft = DigitalPortImpl(INPUT, "SL", description = pinText("serialLeft"))
    val serialRight = DigitalPortImpl(OUTPUT, "SR", description = pinText("serialRight"))
    val directionInput = DigitalPortImpl(INPUT, "!(Right)\\/Left", NEGATIVE, description = pinText("direction"))
    val shiftLoadInput = DigitalPortImpl(INPUT, "!(SH)\\/LD", description = controlText("shiftLoad", POSITIVE))
    private val inputs = mutableListOf<DigitalPort>()
    private val outputs = mutableListOf<DigitalPort>()

    val dataPortCount: Int get() = if (combineDataBits) 1 else numberOfStages

    fun getDataInput(index: Int) = inputs[index]
    fun getDataOutput(index: Int) = outputs[index]

    private var stages = BooleanArray(0)
    fun stageValue(stage: Int) = stages[stage]

    var numberOfStages: Int = numberOfStages
        set(value) {
            require(value in STAGE_RANGE)
            if (field == value) return
            field = value
            updateStages()
            stateChanged()
        }

    var shiftDirection = false
        set(value) {
            if (field == value) return
            field = value
            serialLeft.portType = if (value) INOUT else INPUT
            serialRight.portType = if (value) INOUT else OUTPUT
            serialLeft.description = Description(pinText(if (value) "serialLeft.bidirectional" else "serialLeft"))
            serialRight.description = Description(pinText(if (value) "serialRight.bidirectional" else "serialRight"))
            if (value) addPort(directionInput, 6) else removePort(directionInput)
            stateChanged()
        }

    var parallelLoad = false
        set(value) {
            if (field == value) return
            field = value
            if (value) addPort(shiftLoadInput, 7) else removePort(shiftLoadInput)
            updateStages()
            stateChanged()
        }

    var parallelOutput = true
        set(value) {
            if (field == value) return
            field = value
            updateStages()
            stateChanged()
        }

    var combineDataBits = false
        set(value) {
            if (field == value) return
            field = value
            updateStages()
            stateChanged()
        }

    var enableLogic: Logic
        get() = enableInput.logic
        set(value) {
            if (value == enableInput.logic) return
            enableInput.logic = value
            enableInput.name = if (value == POSITIVE) "E" else "!E"
            enableInput.description = Description(controlText("enable", value))
            stateChanged()
        }

    var resetLogic: Logic
        get() = resetInput.logic
        set(value) {
            if (value == resetInput.logic) return
            resetInput.logic = value
            resetInput.name = if (value == POSITIVE) "R" else "!R"
            resetInput.description = Description(controlText("reset", value))
            stateChanged()
        }

    var clockLogic: Logic
        get() = clockInput.logic
        set(value) {
            if (value == clockInput.logic) return
            clockInput.logic = value
            clockInput.name = if (value == POSITIVE) "CLK" else "!(CLK)"
            clockInput.description = Description(controlText("clock", value))
            stateChanged()
        }

    var shiftLoadLogic: Logic
        get() = shiftLoadInput.logic
        set(value) {
            if (value == shiftLoadInput.logic) return
            shiftLoadInput.logic = value
            shiftLoadInput.name = if (value == POSITIVE) "!(SH)\\/LD" else "SH\\/!(LD)"
            shiftLoadInput.description = Description(controlText("shiftLoad", value))
            stateChanged()
        }

    init {
        require(numberOfStages in STAGE_RANGE)
        propagationDelay = LongValueImpl(100)
        addPort(clockInput)
        addPort(enableInput)
        addPort(resetInput)
        addPort(serialLeft)
        addPort(serialRight)
        updateStages()
    }

    // Keep port IDs stable across configuration changes and XML round trips.
    private fun updateStages() {
        stages = BooleanArray(numberOfStages)
        updateDataPorts(inputs, parallelLoad, INPUT, "I", 8)
        updateDataPorts(outputs, parallelOutput, OUTPUT, "O", 9)
    }

    private fun updateDataPorts(
        ports: MutableList<DigitalPort>,
        enabled: Boolean,
        type: PortType,
        prefix: String,
        firstId: Int,
    ) {
        val count = if (enabled) dataPortCount else 0
        while (ports.size > count) removePort(ports.removeLast())
        while (ports.size < count) {
            val index = ports.size
            val port = DigitalPortImpl(type, "$prefix$index")
            addPort(port, firstId + 2 * index)
            ports.add(port)
        }
        ports.firstOrNull()?.let {
            it.name = if (combineDataBits) prefix else "${prefix}0"
            it.bitWidth = if (combineDataBits) BitWidth.of(numberOfStages) else BitWidth.BW_1
        }
    }

    override fun executionInitialize(signalHandler: SignalHandler) {
        super.executionInitialize(signalHandler)
        stages.fill(false)
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        publish(!shiftDirection || directionInput.asserted, signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value, createActorData(null))
    }

    override fun createActorData(inputPort: InputPort<*>?, force: Boolean, signal: Any?): GraphActorData =
        if (inputPort === clockInput || inputPort === resetInput || inputPort === directionInput) {
            SampledGraphActorData(inputPort, getInputs(), force)
        } else {
            super.createActorData(inputPort, force, signal)
        }

    private fun calculate(data: GraphActorData, handler: SignalHandler) {
        val changed = data.changedPort
        when (changed) {
            clockInput, resetInput, directionInput, null -> Unit
            else -> return
        }

        fun asserted(port: DigitalPort): Boolean {
            val bit = data.getSignal<DigitalSignal>(port.portId)!!.bitAt(0)
            return port.logic.evaluate(effectiveGateInputBit(bit).isSet)
        }

        val right = !shiftDirection || asserted(directionInput)
        if (asserted(resetInput)) {
            stages.fill(false)
        } else if (changed === clockInput && !handler.isInitializationEvent && asserted(clockInput) && asserted(enableInput)) {
            when {
                parallelLoad && asserted(shiftLoadInput) -> {
                    if (combineDataBits) {
                        val word = data.getSignal<DigitalSignal>(inputs.single().portId)!!
                        stages.indices.forEach { stages[it] = effectiveGateInputBit(word.bitAt(it)).isSet }
                    } else {
                        stages.indices.forEach { stages[it] = asserted(inputs[it]) }
                    }
                }
                right -> {
                    stages.copyInto(stages, destinationOffset = 1, endIndex = stages.lastIndex)
                    stages[0] = asserted(serialLeft)
                }
                else -> {
                    stages.copyInto(stages, startIndex = 1)
                    stages[stages.lastIndex] = asserted(serialRight)
                }
            }
        } else if (changed !== directionInput && changed != null) {
            return
        }
        publish(right, handler)
    }

    internal fun combinedValue(): DigitalSignal {
        var word = 0UL
        for (index in stages.indices) {
            if (stages[index]) word = word or (1UL shl index)
        }
        return DigitalSignalFactory.of(BitWidth.of(numberOfStages), word)
    }

    private fun publish(right: Boolean, handler: SignalHandler) {
        if (shiftDirection) {
            val left = if (right) DigitalSignalFactory.undefined(BitWidth.BW_1) else DigitalSignalFactory.of(stages.first())
            serialLeft.setOutgoingSignalBuffered(left, handler)
        }
        val end = if (right) DigitalSignalFactory.of(stages.last()) else DigitalSignalFactory.undefined(BitWidth.BW_1)
        serialRight.setOutgoingSignalBuffered(end, handler)
        if (parallelOutput && combineDataBits) {
            outputs.single().setOutgoingSignalBuffered(combinedValue(), handler)
        } else {
            outputs.forEachIndexed { index, port ->
                port.setOutgoingSignalBuffered(DigitalSignalFactory.of(stages[index]), handler)
            }
        }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        writer.writeInt("numberOfStages", numberOfStages)
        writer.writeBoolean("shiftDirection", shiftDirection)
        writer.writeBoolean("parallelLoad", parallelLoad)
        writer.writeBoolean("parallelOutput", parallelOutput)
        writer.writeBoolean("combineDataBits", combineDataBits)
        writer.writeString("enableLogic", enableLogic.customName)
        writer.writeString("resetLogic", resetLogic.customName)
        writer.writeString("shiftLoadLogic", shiftLoadLogic.customName)
        writer.writeString("clockLogic", clockLogic.customName)
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        combineDataBits = reader.hasAttribute("combineDataBits") && reader.readBoolean("combineDataBits")
        numberOfStages = reader.readInt("numberOfStages")
        shiftDirection = reader.readBoolean("shiftDirection")
        parallelLoad = reader.readBoolean("parallelLoad")
        parallelOutput = reader.readBoolean("parallelOutput")
        enableLogic = if (reader.hasAttribute("enableLogic")) Logic.withName(reader.readString("enableLogic")) else NEGATIVE
        resetLogic = Logic.withName(reader.readString("resetLogic"))
        shiftLoadLogic = Logic.withName(reader.readString("shiftLoadLogic"))
        clockLogic = Logic.withName(reader.readString("clockLogic"))
    }
}
