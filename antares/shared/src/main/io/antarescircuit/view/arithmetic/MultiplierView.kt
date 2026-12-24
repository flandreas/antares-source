package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.model.arithmetic.Multiplier

class MultiplierView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Multiplier = Multiplier(),
) : AbstractArithmeticView<Multiplier>(styleProvider, model, "MUL") {

    var signedOperation: Boolean
        get() = model.signedOperation
        set(value) {
            model.signedOperation = value
        }

    var splitProduct: Boolean
        get() = model.splitProduct
        set(value) {
            model.splitProduct = value
        }

    var useCarryIn: Boolean
        get() = model.useCarryIn
        set(value) {
            model.useCarryIn = value
        }

    override fun modelExchanged(oldModel: Multiplier?) {
        super.modelExchanged(oldModel)
        updateOptionalPins()
    }

    override fun handleStateChanged(event: GraphElementEvent) {
        if (event.signalHandler == null) updateOptionalPins()
        super.handleStateChanged(event)
    }

    private fun updateOptionalPins() {
        getPortView(model.carryIn)!!.visible = useCarryIn
        getPortView(model.carryOut)!!.visible = splitProduct
    }
}
