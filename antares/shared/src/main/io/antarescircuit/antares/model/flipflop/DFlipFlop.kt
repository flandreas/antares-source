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

class DFlipFlop : AbstractFlipFlop(BASE_KEY) {

    companion object {

        const val BASE_KEY = "antares.dFlipFlop"

        private const val DATA_BASE_KEY = "$BASE_KEY.d"
        const val DATA_LOGIC_BASE_KEY = "$DATA_BASE_KEY.logic"
        private const val DATA_NAME = "D"
        private const val DATA_NOT_NAME = "!D"
    }

    override val supportTriggerSelection: Boolean get() = true

    var dataLogic: Logic = POSITIVE
        set(value) {
            if (field != value) {
                field = value
                dataInput.name = dataPortName
                dataInput.logic = value
                stateChanged()
            }
        }

    val dataInput: DigitalPort get() = getPort<DigitalPort>(MAX_PORT_ID + 1) as DigitalPort

    /** ---- Life cycle */

    init {
        addPort(DigitalPortImpl(
            INPUT,
            name = dataPortName,
            logic = POSITIVE,
            description = TranslatableText(Translations.getString("$DATA_BASE_KEY.desc"))
        ))
    }

    /** ---- [AbstractFlipFlop] */

    override val triggerRequired: Boolean get() = true

    override fun nextState(data: GraphActorData): Boolean = isAsserted(dataInput, data)

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        if (reader.hasAttribute("dataLogic")) {
            dataLogic = Logic.withName(reader.readString("dataLogic"))
        }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (dataLogic != POSITIVE) {
            writer.writeString("dataLogic", dataLogic.customName)
        }
    }

    /** ---- [DFlipFlop] */

    private val dataPortName: String get() =
        when (dataLogic) {
            POSITIVE -> DATA_NAME
            NEGATIVE -> DATA_NOT_NAME
        }
}
