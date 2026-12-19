package io.antarescircuit.antares.view.plexer

import io.antarescircuit.antares.model.plexer.Demultiplexer
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider

class DemultiplexerView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Demultiplexer = Demultiplexer(),
) : AbstractPlexerView<Demultiplexer>(styleProvider, model)
