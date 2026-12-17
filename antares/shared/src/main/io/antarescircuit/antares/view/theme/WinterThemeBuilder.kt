package io.antarescircuit.antares.view.theme

import io.antarescircuit.antares.view.style.AntaresTheme
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.CompositeColor

object WinterThemeBuilder : AbstractAntaresLightThemeBuilder("Winter") {

	private val SKY_BLUE = CompositeColor(
		foregroundColor = Color(69, 113, 180),
		backgroundColor = Color(220, 237, 250)
	)

	/** The component color used by the Winter theme (the web editor uses a higher-contrast shade). */
	var objectColor: CompositeColor = SKY_BLUE

	override fun build(): AntaresTheme = standardForColor(objectColor)
}