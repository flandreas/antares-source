package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.model.arithmetic.Adder

class AdderView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Adder = Adder(),
) : AbstractArithmeticView<Adder>(styleProvider, model, "ADD")
