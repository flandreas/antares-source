package io.antarescircuit.view.arithmetic

import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.model.arithmetic.Negator

class NegatorView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Negator = Negator(),
) : AbstractArithmeticView<Negator>(styleProvider, model, "NEG")
