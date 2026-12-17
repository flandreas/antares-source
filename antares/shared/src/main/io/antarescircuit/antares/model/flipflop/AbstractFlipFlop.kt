package io.antarescircuit.antares.model.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.antares.model.OutputAnnotation
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.Trigger.EDGE
import io.antarescircuit.antares.model.Trigger.LEVEL
import io.antarescircuit.antares.model.gate.effectiveGateInputBit
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.Bit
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

abstract class AbstractFlipFlop(
    private val baseResourceKey: String,
) : CalculatingVertice(CALCULATOR), FlipFlop {

    companion object {

        private const val FLIP_FLOP_BASE_KEY = "antares.flipflop"

        private const val Q_BASE_KEY = "$FLIP_FLOP_BASE_KEY.q"
        private const val Q_NEG_BASE_KEY = "$FLIP_FLOP_BASE_KEY.qNeg"

        private const val PRESET_BASE_KEY = "$FLIP_FLOP_BASE_KEY.preset"
        const val PRESET_LOGIC_BASE_KEY = "$PRESET_BASE_KEY.logic"

        private const val CLEAR_BASE_KEY = "$FLIP_FLOP_BASE_KEY.clear"
        const val CLEAR_LOGIC_BASE_KEY = "$CLEAR_BASE_KEY.logic"

        const val TRIGGER_BASE_KEY = "$FLIP_FLOP_BASE_KEY.trigger"
        const val TRIGGER_LOGIC_BASE_KEY = "$TRIGGER_BASE_KEY.logic"

        private const val TRIGGER_CLOCK_NAME = "C"
        private const val TRIGGER_CLOCK_NEG_NAME = "!C"
        private const val TRIGGER_ENABLE_NAME = "E"
        private const val TRIGGER_ENABLE_NEG_NAME = "!E"

        private const val PRESET_NAME = "PRE"
        private const val PRESET_NEG_NAME = "!(PRE)"

        private const val CLEAR_NAME = "CLR"
        private const val CLEAR_NEG_NAME = "!(CLR)"

        const val USE_PRESET_CLEAR_BASE_KEY = "$FLIP_FLOP_BASE_KEY.usePresetClear"

        const val MASTER_SLAVE_BASE_KEY = "$FLIP_FLOP_BASE_KEY.masterSlave"

        protected const val MAX_PORT_ID = 5

        private val CALCULATOR = object : VerticeCalculator<AbstractFlipFlop> {

            override fun calculate(vertice: AbstractFlipFlop, data: GraphActorData, signalHandler: SignalHandler) {
                if (vertice.usePresetClear) {
                    if (vertice.isAsserted(vertice.presetInput, data)) {
                        vertice.pendingState = null
                        vertice.setState(true, signalHandler)
                        return
                    }
                    if (vertice.isAsserted(vertice.clearInput, data)) {
                        vertice.pendingState = null
                        vertice.setState(false, signalHandler)
                        return
                    }
                }
                when (vertice.trigger) {
                    null -> consumeDataInputs(vertice, data, signalHandler)
                    LEVEL -> if (vertice.isAsserted(vertice.triggerInput, data)) {
                        consumeDataInputs(vertice, data, signalHandler)
                    }
                    EDGE -> calculateEdgeTrigger(vertice, data, signalHandler)
                }
            }

            private fun consumeDataInputs(vertice: AbstractFlipFlop, data: GraphActorData, signalHandler: SignalHandler) {
                vertice.nextState(data)?.let { vertice.setState(it, signalHandler) }
            }

            private fun calculateEdgeTrigger(vertice: AbstractFlipFlop, data: GraphActorData, signalHandler: SignalHandler) {
                if (signalHandler.isInitializationEvent || data.changedPort !== vertice.triggerInput) {
                    return
                }
                if (vertice.isEdgeTriggerInputAsserted(data, signalHandler)) {
                    if (vertice.masterSlave) {
                        vertice.pendingState = vertice.nextState(data)
                    } else {
                        consumeDataInputs(vertice, data, signalHandler)
                    }
                } else if (vertice.masterSlave) {
                    vertice.pendingState?.let {
                        vertice.pendingState = null
                        vertice.setState(it, signalHandler)
                    }
                }
            }
        }
    }

    /** State sampled on the active clock edge, awaiting the opposite edge. */
    private var pendingState: Boolean? = null

    /** ---- [FlipFlop] interface */

    override var trigger: Trigger? = EDGE
        set(value) {
            require(value != null || !triggerRequired) { "This flip-flop requires a trigger" }
            if (field != value) {
                field = value
                triggerInput.name = triggerPortName
                if (value != null) {
                    triggerInput.trigger = value
                } else {
                    // Without (synchronous) trigger, asynchronous preset/clear is redundant
                    usePresetClear = false
                }

                if (value != EDGE) {
                    masterSlave = false
                }
                stateChanged()
            }
        }

    override var triggerLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                triggerInput.name = triggerPortName
                triggerInput.logic = value
                stateChanged()
            }
        }

    override var usePresetClear: Boolean = false

    override var clearLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                clearInput.name = clearPortName
                clearInput.logic = value
                stateChanged()
            }
        }

    override var presetLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                presetInput.name = presetPortName
                presetInput.logic = value
                stateChanged()
            }
        }

    override var masterSlave: Boolean = false
        set(value) {
            if (field != value) {
                pendingState = null
                field = value
                qOutput.outputAnnotation = OutputAnnotation.ofMasterSlave(value)
                qNegOutput.outputAnnotation = OutputAnnotation.ofMasterSlave(value)
                stateChanged()
            }
        }

    override val qOutput: DigitalPort get() = getPort<DigitalSignal>(1) as DigitalPort
    override val qNegOutput: DigitalPort get() = getPort<DigitalSignal>(2) as DigitalPort
    override val presetInput: DigitalPort get() = getPort<DigitalSignal>(3) as DigitalPort
    override val clearInput: DigitalPort get() = getPort<DigitalSignal>(4) as DigitalPort
    override val triggerInput: DigitalPort get() = getPort<DigitalSignal>(5) as DigitalPort

    /** ---- Life cycle */

    init {
        propagationDelay = LongValueImpl(60)

        // Port names are not translated, as they can be referenced by DSL scripts

        addPort(DigitalPortImpl(
            OUTPUT,
            name = "Q",
            description = TranslatableText(Translations.getString("$Q_BASE_KEY.desc"))
        ))
        addPort(DigitalPortImpl(
            OUTPUT,
            name = "!Q",
            description = TranslatableText(Translations.getString("$Q_NEG_BASE_KEY.desc")),
            logic = NEGATIVE
        ))
        addPort(DigitalPortImpl(
            INPUT,
            name = presetPortName,
            description = TranslatableText(Translations.getString("$PRESET_BASE_KEY.desc")),
            logic = POSITIVE
        ))
        addPort(DigitalPortImpl(
            INPUT,
            name = clearPortName,
            description = TranslatableText(Translations.getString("$CLEAR_BASE_KEY.desc")),
            logic = POSITIVE
        ))
        addPort(DigitalPortImpl(
            INPUT,
            name = triggerPortName,
            description = TranslatableText(Translations.getString("$TRIGGER_BASE_KEY.desc")),
            trigger = EDGE
        ))
    }

    /** --- [GraphElement] */

    override val type: String get() = Translations.getString("$baseResourceKey.name")
    override val typeDesc: String? get() = Translations.getOptionalString("$baseResourceKey.desc")

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalBoolean("usePresetClear")?.let { usePresetClear = it }
        reader.readOptionalBoolean("masterSlave")?.let { masterSlave = it }
        if (supportTriggerSelection) {
            trigger = reader.readOptionalString("trigger")?.let { Trigger.withName(it) }
                ?: if (triggerRequired) EDGE else null
        }
        reader.readOptionalString("triggerLogic")?.let { triggerLogic = Logic.withName(it) }
        reader.readOptionalString("presetLogic")?.let { presetLogic = Logic.withName(it) }
        reader.readOptionalString("clearLogic")?.let { clearLogic = Logic.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (usePresetClear) {
            writer.writeBoolean("usePresetClear", usePresetClear)
        }
        if (masterSlave) {
            writer.writeBoolean("masterSlave", masterSlave)
        }
        if (supportTriggerSelection && trigger != null) {
            writer.writeString("trigger", trigger!!.customName)
        }
        if (triggerLogic != POSITIVE) {
            writer.writeString("triggerLogic", triggerLogic.customName)
        }
        if (presetLogic != POSITIVE) {
            writer.writeString("presetLogic", presetLogic.customName)
        }
        if (clearLogic != POSITIVE) {
            writer.writeString("clearLogic", clearLogic.customName)
        }
    }

    override fun executionInitialize(signalHandler: SignalHandler) {
        super.executionInitialize(signalHandler)
        pendingState = null
    }

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        qOutput.setOutgoingSignalBuffered(DigitalSignalFactory.of(Bit.False), signalHandler)
        qNegOutput.setOutgoingSignalBuffered(DigitalSignalFactory.of(Bit.True), signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value, createActorData(null))
    }

    /** ---- [AbstractFlipFlop] */

    /** Whether an absent trigger is forbidden and defaults to [Trigger.EDGE] when loading. */
    protected open val triggerRequired: Boolean get() = false

    override fun createActorData(inputPort: InputPort<*>?, force: Boolean, signal: Any?): GraphActorData =
        if (trigger == EDGE && (inputPort == triggerInput || inputPort == presetInput || inputPort == clearInput)) {
            SampledGraphActorData(inputPort, getInputs(), force)
        } else {
            super.createActorData(inputPort, force, signal)
        }

    /** Returns the state selected by the data inputs, or `null` to keep the current state. */
    protected abstract fun nextState(data: GraphActorData): Boolean?

    protected fun isAsserted(port: DigitalPort, data: GraphActorData): Boolean =
        port.logic.evaluate(effectiveGateInputBit(data.getSignal<DigitalSignal>(port.portId)!!.bitAt(0)).isSet)

    private val triggerPortName: String get() =
        when (trigger) {
            null, EDGE -> when (triggerLogic) {
                POSITIVE -> TRIGGER_CLOCK_NAME
                NEGATIVE -> TRIGGER_CLOCK_NEG_NAME
            }
            LEVEL -> when (triggerLogic) {
                POSITIVE -> TRIGGER_ENABLE_NAME
                NEGATIVE -> TRIGGER_ENABLE_NEG_NAME
            }
        }

    private val presetPortName: String get() =
        when (presetLogic) {
            POSITIVE -> PRESET_NAME
            NEGATIVE -> PRESET_NEG_NAME
        }

    private val clearPortName: String get() =
        when (clearLogic) {
            POSITIVE -> CLEAR_NAME
            NEGATIVE -> CLEAR_NEG_NAME
        }

    protected fun setState(state: Boolean, signalHandler: SignalHandler) {
        qOutput.setOutgoingSignalBuffered(DigitalSignalFactory.of(state), signalHandler)
        qNegOutput.setOutgoingSignalBuffered(DigitalSignalFactory.of(!state), signalHandler)
    }

    fun isEdgeTriggerInputAsserted(data: GraphActorData, signalHandler: SignalHandler): Boolean {
        val b = trigger == EDGE
            && !signalHandler.isInitializationEvent
            && data.changedPort === triggerInput
        if (!b) {
            return false
        }
        return triggerInput.logic.evaluate(effectiveGateInputBit(data.getSignal<DigitalSignal>(triggerInput.portId)!!.bitAt(0))).isSet
    }
}
