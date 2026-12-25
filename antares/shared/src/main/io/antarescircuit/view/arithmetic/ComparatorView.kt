package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.model.arithmetic.Comparator

class ComparatorView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Comparator = Comparator(),
) : AbstractArithmeticView<Comparator>(styleProvider, model, "CMP") {

    var signedOperation: Boolean
        get() = model.signedOperation
        set(value) {
            model.signedOperation = value
        }
}
