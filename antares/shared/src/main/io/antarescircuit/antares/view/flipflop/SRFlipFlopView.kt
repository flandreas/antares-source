package io.antarescircuit.antares.view.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.geom.Direction.WEST
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL

class SRFlipFlopView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: SRFlipFlop = SRFlipFlop()
) : AbstractFlipFlopView<SRFlipFlop>(styleProvider, model) {

    /** ---- UI bean properties */

    @Suppress("unused") // Reflection
    var setLogic: Logic
        get() = model.setLogic
        set(value) {
            model.setLogic = value
        }

    @Suppress("unused") // Reflection
    var resetLogic: Logic
        get() = model.resetLogic
        set(value) {
            model.resetLogic = value
        }

    /** ---- Life cycle */

    init {
        modelExchanged(null)
    }

    override fun createPortViews() {
        createOutputAndPresetClearPortViews()

        // S
        addPortView(DigitalPortView(
            styleProvider,
            model.setInput,
            LENGTH,
            0,
            WEST,
            INTERNAL
        ))

        // R
        addPortView(DigitalPortView(
            styleProvider,
            model.resetInput,
            LENGTH,
            hInt(8),
            WEST,
            INTERNAL
        ))
    }
}