package io.antarescircuit.antares.view.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.JKFlipFlop
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.geom.Direction.WEST
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL

class JKFlipFlopView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: JKFlipFlop = JKFlipFlop()
) : AbstractFlipFlopView<JKFlipFlop>(styleProvider, model) {

    /** ---- UI bean properties */

    @Suppress("unused") // Reflection
    var jLogic: Logic
        get() = model.jLogic
        set(value) {
            model.jLogic = value
        }

    @Suppress("unused") // Reflection
    var kLogic: Logic
        get() = model.kLogic
        set(value) {
            model.kLogic = value
        }

    /** ---- Life cycle */

    init {
        modelExchanged(null)
    }

    override fun createPortViews() {
        createOutputAndPresetClearPortViews()

        // J
        addPortView(DigitalPortView(
            styleProvider,
            model.jInput,
            LENGTH,
            0,
            WEST,
            INTERNAL
        ))

        // K
        addPortView(DigitalPortView(
            styleProvider,
            model.kInput,
            LENGTH,
            hInt(8),
            WEST,
            INTERNAL
        ))
    }
}
