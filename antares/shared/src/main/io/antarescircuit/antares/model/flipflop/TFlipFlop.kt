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
 * A [FlipFlop] that toggles its state when being triggered if [tInput] is asserted.
 */
class TFlipFlop : AbstractFlipFlop(BASE_KEY) {

    companion object {

        const val BASE_KEY = "antares.tFlipFlop"

        private const val T_BASE_KEY = "$BASE_KEY.t"
        const val T_LOGIC_BASE_KEY = "$T_BASE_KEY.logic"
        private const val T_NAME = "T"
        private const val T_NOT_NAME = "!T"
    }

    var tLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                tInput.name = tPortName
                tInput.logic = value
                stateChanged()
            }
        }

    val tInput: DigitalPort get() = getPort<DigitalPort>(MAX_PORT_ID + 1) as DigitalPort

    /** ---- [Life cycle] */

    init {
        addPort(
            DigitalPortImpl(
                INPUT,
                name = tPortName,
                logic = POSITIVE,
                description = TranslatableText(Translations.getString("$T_BASE_KEY.desc"))
            )
        )
    }

    /** ---- [AbstractFlipFlop] */

    override val supportTriggerSelection: Boolean get() = false

    override val triggerRequired: Boolean get() = true

    override fun nextState(data: GraphActorData): Boolean? {
        return if (isAsserted(tInput, data)) {
            !qOutput.getOutgoingSignal()!!.bitAt(0).isSet
        } else {
            null
        }
    }

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("tLogic")?.let { tLogic = Logic.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (tLogic != POSITIVE) {
            writer.writeString("tLogic", tLogic.customName)
        }
    }

    /** ---- [TFlipFlop] */

    private val tPortName: String get() =
        when (tLogic) {
            POSITIVE -> T_NAME
            NEGATIVE -> T_NOT_NAME
        }
}
