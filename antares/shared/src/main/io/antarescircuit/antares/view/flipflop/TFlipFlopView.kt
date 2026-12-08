package io.antarescircuit.antares.view.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.TFlipFlop
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.geom.Direction.WEST
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL

class TFlipFlopView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: TFlipFlop = TFlipFlop()
) : AbstractFlipFlopView<TFlipFlop>(styleProvider, model) {

    /** ---- UI bean properties */

    @Suppress("unused") // Reflection
    var tLogic: Logic
        get() = model.tLogic
        set(value) {
            model.tLogic = value
        }

    /** ---- Life cycle */

    init {
        modelExchanged(null)
    }

    override fun createPortViews() {
        createOutputAndPresetClearPortViews()

        // T
        addPortView(DigitalPortView(
            styleProvider,
            model.tInput,
            LENGTH,
            0,
            WEST,
            INTERNAL
        ))
    }
}