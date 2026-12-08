package io.antarescircuit.antares.model.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.PortType.INPUT
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

/**
 * A [FlipFlop] with an input "S" for setting the flip-flop and an input "R" for resetting it.
 * The input values S = R = 1 are considered illegal.
 */
class SRFlipFlop : AbstractFlipFlop(BASE_KEY) {

    companion object {

        const val BASE_KEY = "antares.srFlipFlop"

        private const val SET_BASE_KEY = "$BASE_KEY.set"
        const val SET_LOGIC_BASE_KEY = "$SET_BASE_KEY.logic"
        private const val SET_NAME = "S"
        private const val SET_NOT_NAME = "!S"

        private const val RESET_BASE_KEY = "$BASE_KEY.reset"
        const val RESET_LOGIC_BASE_KEY = "$RESET_BASE_KEY.logic"
        private const val RESET_NAME = "R"
        private const val RESET_NOT_NAME = "!R"
    }

    var setLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                setInput.name = setPortName
                setInput.logic = value
                stateChanged()
            }
        }

    var resetLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                resetInput.name = resetPortName
                resetInput.logic = value
            }
        }

    val setInput: DigitalPort get() = getPort<DigitalPort>(MAX_PORT_ID + 1) as DigitalPort
    val resetInput: DigitalPort get() = getPort<DigitalPort>(MAX_PORT_ID + 2) as DigitalPort

    /** ---- Life cycle */

    init {
        addPort(DigitalPortImpl(
            INPUT,
            name = setPortName,
            logic = POSITIVE,
            description = TranslatableText(Translations.getString("$SET_BASE_KEY.desc"))
        ))
        addPort(DigitalPortImpl(
            INPUT,
            name = resetPortName,
            logic = POSITIVE,
            description = TranslatableText(Translations.getString("$RESET_BASE_KEY.desc"))
        ))
    }

    /** ---- [AbstractFlipFlop] */

    override val supportTriggerSelection: Boolean get() = true

    override fun nextState(data: GraphActorData): Boolean? = when {
        isAsserted(setInput, data) -> true
        isAsserted(resetInput, data) -> false
        else -> null
    }

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        if (reader.hasAttribute("setLogic")) {
            setLogic = Logic.withName(reader.readString("setLogic"))
        }
        if (reader.hasAttribute("resetLogic")) {
            resetLogic = Logic.withName(reader.readString("resetLogic"))
        }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (setLogic != POSITIVE) {
            writer.writeString("setLogic", setLogic.customName)
        }
        if (resetLogic != POSITIVE) {
            writer.writeString("resetLogic", resetLogic.customName)
        }
    }

    /** ---- [SRFlipFlop] */

    private val setPortName: String get() =
        when (setLogic) {
            POSITIVE -> SET_NAME
            NEGATIVE -> SET_NOT_NAME
        }

    private val resetPortName: String get() =
        when (resetLogic) {
            POSITIVE -> RESET_NAME
            NEGATIVE -> RESET_NOT_NAME
        }
}
