package io.antarescircuit.antares.view.plexer

import io.antarescircuit.antares.model.plexer.Multiplexer
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider

class MultiplexerView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Multiplexer = Multiplexer(),
) : AbstractPlexerView<Multiplexer>(styleProvider, model)
