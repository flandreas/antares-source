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
 * Behaves like an edge-triggered [SRFlipFlop] that replaces the illegal S = R = 1 condition
 * with a toggle command.
 */
class JKFlipFlop : AbstractFlipFlop(BASE_KEY) {

    companion object {

        const val BASE_KEY = "antares.jkFlipFlop"

        private const val J_BASE_KEY = "$BASE_KEY.j"
        const val J_LOGIC_BASE_KEY = "$J_BASE_KEY.logic"
        private const val J_NAME = "J"
        private const val J_NOT_NAME = "!J"

        private const val K_BASE_KEY = "$BASE_KEY.k"
        const val K_LOGIC_BASE_KEY = "$K_BASE_KEY.logic"
        private const val K_NAME = "K"
        private const val K_NOT_NAME = "!K"
    }

    var jLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                jInput.name = jPortName
                jInput.logic = value
                stateChanged()
            }
        }

    var kLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                kInput.name = kPortName
                kInput.logic = value
                stateChanged()
            }
        }

    val jInput: DigitalPort get() = getPort<DigitalPort>(MAX_PORT_ID + 1) as DigitalPort
    val kInput: DigitalPort get() = getPort<DigitalPort>(MAX_PORT_ID + 2) as DigitalPort

    /** ---- [Life cycle] */

    init {
        addPort(
            DigitalPortImpl(
                INPUT,
                name = jPortName,
                logic = POSITIVE,
                description = TranslatableText(Translations.getString("$J_BASE_KEY.desc"))
            )
        )
        addPort(
            DigitalPortImpl(
                INPUT,
                name = kPortName,
                logic = POSITIVE,
                description = TranslatableText(Translations.getString("$K_BASE_KEY.desc"))
            )
        )
    }

    /** ---- [AbstractFlipFlop] */

    override val supportTriggerSelection: Boolean get() = false

    override val triggerRequired: Boolean get() = true

    override fun nextState(data: GraphActorData): Boolean? {
        val j = isAsserted(jInput, data)
        val k = isAsserted(kInput, data)
        return when {
            j && k -> !qOutput.getOutgoingSignal()!!.bitAt(0).isSet
            j -> true
            k -> false
            else -> null
        }
    }

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("jLogic")?.let { jLogic = Logic.withName(it) }
        reader.readOptionalString("kLogic")?.let { kLogic = Logic.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (jLogic != POSITIVE) {
            writer.writeString("jLogic", jLogic.customName)
        }
        if (kLogic != POSITIVE) {
            writer.writeString("kLogic", kLogic.customName)
        }
    }

    /** ---- [JKFlipFlop] */

    private val jPortName: String get() =
        when (jLogic) {
            POSITIVE -> J_NAME
            NEGATIVE -> J_NOT_NAME
        }

    private val kPortName: String get() =
        when (kLogic) {
            POSITIVE -> K_NAME
            NEGATIVE -> K_NOT_NAME
        }
}
