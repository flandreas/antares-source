package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.model.arithmetic.Divider

class DividerView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Divider = Divider(),
) : AbstractArithmeticView<Divider>(styleProvider, model, "DIV") {

    var signedOperation: Boolean
        get() = model.signedOperation
        set(value) {
            model.signedOperation = value
        }

    var useHighDividend: Boolean
        get() = model.useHighDividend
        set(value) {
            model.useHighDividend = value
        }

    override fun modelExchanged(oldModel: Divider?) {
        super.modelExchanged(oldModel)
        updateHighDividendVisibility()
    }

    override fun handleStateChanged(event: GraphElementEvent) {
        if (event.signalHandler == null) updateHighDividendVisibility()
        super.handleStateChanged(event)
    }

    private fun updateHighDividendVisibility() {
        getPortView(model.highDividend)!!.visible = useHighDividend
    }
}
