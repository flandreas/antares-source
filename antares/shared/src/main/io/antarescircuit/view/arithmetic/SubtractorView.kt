package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.model.arithmetic.Subtractor

class SubtractorView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Subtractor = Subtractor(),
) : AbstractArithmeticView<Subtractor>(styleProvider, model, "SUB")
