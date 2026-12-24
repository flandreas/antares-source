package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.model.arithmetic.Shifter
import io.antarescircuit.model.arithmetic.ShiftDirection
import io.antarescircuit.model.arithmetic.ShiftMode

class ShifterView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Shifter = Shifter(),
) : AbstractArithmeticView<Shifter>(styleProvider, model, "SHF") {

    var shiftDirection: ShiftDirection
        get() = model.shiftDirection
        set(value) {
            model.shiftDirection = value
        }

    var dynamicShiftDirection: Boolean
        get() = model.dynamicShiftDirection
        set(value) {
            model.dynamicShiftDirection = value
        }

    var mode: ShiftMode
        get() = model.mode
        set(value) {
            model.mode = value
        }

    override fun modelExchanged(oldModel: Shifter?) {
        super.modelExchanged(oldModel)
        updateDirectionVisibility()
    }

    override fun handleStateChanged(event: GraphElementEvent) {
        if (event.signalHandler == null) updateDirectionVisibility()
        super.handleStateChanged(event)
    }

    private fun updateDirectionVisibility() {
        getPortView(model.directionInput)!!.visible = dynamicShiftDirection
    }
}
