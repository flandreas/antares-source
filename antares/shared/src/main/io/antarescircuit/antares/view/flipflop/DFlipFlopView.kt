package io.antarescircuit.antares.view.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.geom.Direction.WEST
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL

class DFlipFlopView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: DFlipFlop = DFlipFlop()
) : AbstractFlipFlopView<DFlipFlop>(styleProvider, model) {

    /** ---- UI bean properties */

    var dataLogic: Logic
        get() = model.dataLogic
        set(value) {
            model.dataLogic = value
        }

    /** ---- Life cycle */

    init {
        modelExchanged(null)
    }

    override fun createPortViews() {
        createOutputAndPresetClearPortViews()

        // D
        addPortView(DigitalPortView(
            styleProvider,
            model.dataInput,
            LENGTH,
            0,
            WEST,
            INTERNAL
        ))
    }
}