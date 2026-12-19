package io.antarescircuit.antares.view.theme

import io.antarescircuit.antares.view.style.AntaresTheme
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.CompositeColor
import io.antarescircuit.jabbah.draw.graphics.PredefinedColor
import io.antarescircuit.jabbah.draw.graphics.ReferenceColor
import io.antarescircuit.jabbah.draw.style.BasicStyle
import io.antarescircuit.jabbah.draw.style.DrawTheme
import io.antarescircuit.jabbah.draw.style.Style
import io.antarescircuit.jabbah.draw.style.Theme
import io.antarescircuit.jabbah.graph.view.style.EdgeStyle

/**
 * Defines [Theme] property values suggested to be used by light [AntaresTheme]s.
 */
abstract class AbstractAntaresLightThemeBuilder(name: String) : AbstractAntaresThemeBuilder(name) {

	companion object {

		val BACKGROUND_COLOR = CompositeColor(
			foregroundColor = Color(232, 232, 232),
			backgroundColor = Color.WHITE,
			textColor = Color.BLACK)

		private val BACKGROUND_STYLE = BasicStyle(color = BACKGROUND_COLOR, stroke = ANNOTATION_STROKE, font = FONT,)

		private val TEXT_COLOR = CompositeColor(
			foregroundColor = Color.BLACK,
			backgroundColor = BACKGROUND_COLOR.backgroundColor)

		private val TEXT_STYLE = BasicStyle(color = TEXT_COLOR, stroke = ANNOTATION_STROKE, font = TEXT_FONT)

		val TOOLTIP_COLOR = CompositeColor(
			foregroundColor = Color(252, 205, 90),
			backgroundColor = Color(255, 255, 223),
			textColor = Color.BLACK)

		val TOOLTIP_STYLE = BasicStyle(color = TOOLTIP_COLOR, stroke = TOOLTIP_STROKE, font = TOOLTIP_FONT)

		val HIGHLIGHT_COLOR = CompositeColor(foregroundColor = Color.YELLOW, backgroundColor = Color.YELLOW)

		val HIGHLIGHT_STYLE = BasicStyle(color = HIGHLIGHT_COLOR, stroke = HIGHLIGHT_STROKE, font = FONT)

		val EDGE_COLOR = CompositeColor(
			foregroundColor = Color.BLACK,
			backgroundColor = Color(232, 232, 232),
			textColor = Color.BLACK)

		val EDGE_STYLE = EdgeStyle(
			color = EDGE_COLOR,
			stroke = EDGE_STROKE,
			executionStroke = EDGE_EXECUTION_STROKE,
			busStroke = BUS_STROKE,
			font = ANNOTATION_FONT)

		val EXPLANATION_COLOR = CompositeColor(
			foregroundColor = Color.GRAY,
			backgroundColor = Color(240, 240, 240),
			textColor = Color.BLACK)

		val EXPLANATION_STYLE = BasicStyle(color = EXPLANATION_COLOR, stroke = ANNOTATION_STROKE, font = EXPLANATION_FONT)

		val SUBSYSTEM_COLOR = CompositeColor(
			foregroundColor = Color.GRAY,
			backgroundColor = Color(244, 244, 244))

		val SUBSYSTEM_STYLE = BasicStyle(color = SUBSYSTEM_COLOR, stroke = SUBSYSTEM_STROKE, font = SUBSYSTEM_FONT)

		val SELECTION_COLOR = CompositeColor(
			foregroundColor = SELECTION_FOREGROUND_COLOR,
			backgroundColor = BACKGROUND_COLOR.backgroundColor
		)

		val SELECTION_STYLE = BasicStyle(color = SELECTION_COLOR)

		/** The selection style of the light themes built from now on (the web editor uses a higher-contrast one). */
		var selectionStyle: Style = SELECTION_STYLE

		/** Optional reference color override for light themes built from now on (e.g. higher-contrast oscilloscope markers on web). */
		var lightReferenceColors: List<ReferenceColor>? = null

		/** Optional predefined color override for light themes built from now on (e.g. a darker yellow for wires on web). */
		var lightPredefinedColors: List<PredefinedColor>? = null

		/** Optional tooltip and keyboard focus style overrides for light themes built from now on. */
		var lightTooltipStyle: Style? = null
		var lightFocusStyle: Style? = null

		/** Optional detached-view overlay override for light themes built from now on. */
		var lightOverlay: Color? = null

		/** TODO: This should be taken from the current focus color of the System/Target.*/
		private val FOCUS_COLOR = CompositeColor(foregroundColor = Color(48, 131, 251))

		val FOCUS_STYLE = BasicStyle(color = FOCUS_COLOR, stroke = FOCUS_STROKE)

		val SCREEN_COLOR = CompositeColor(
			foregroundColor = Color(67, 67, 67),
			backgroundColor = Color(33, 33, 33),
			textColor = Color.LIGHT_GRAY)

		private fun createBackgroundStyle(backgroundColor: CompositeColor = BACKGROUND_COLOR): Style =
			BasicStyle(color = backgroundColor, stroke = ANNOTATION_STROKE, font = FONT)
	}

	protected fun standardForColor(
		objectColor: CompositeColor,
		backgroundColor: CompositeColor = BACKGROUND_COLOR,
		referenceColors: List<ReferenceColor> = DrawTheme.DEF_REF_COLORS,
		softPinLabels: Boolean = true,
	): AntaresTheme {
		return AntaresTheme(
			name = name,
			dark = false,
			referenceColors = lightReferenceColors ?: referenceColors,
			predefinedColors = lightPredefinedColors ?: DrawTheme.DEF_PREDEFINED_COLORS,
			background = createBackgroundStyle(backgroundColor),
			text = TEXT_STYLE,
			figure = BasicStyle(color = objectColor, stroke = BOX_STROKE, font = FONT, shadow = true),
			tooltip = lightTooltipStyle ?: TOOLTIP_STYLE,
			highlight = HIGHLIGHT_STYLE,
			vertice = BasicStyle(color = objectColor, stroke = BOX_STROKE, font = FONT, shadow = true),
			edge = EDGE_STYLE,
			annotation = BasicStyle(color = objectColor, stroke = ANNOTATION_STROKE, font = ANNOTATION_FONT),
			explanation = EXPLANATION_STYLE,
			subsystem = SUBSYSTEM_STYLE,
			selection = selectionStyle,
			overlay = lightOverlay ?: io.antarescircuit.jabbah.graph.view.style.GraphTheme.DEF_OVERLAY,
			zero = ZERO_COLOR,
			one = ONE_COLOR,
			undefined = UNDEFINED_COLOR,
			wordZero = WORD_ZERO_COLOR,
			word = WORD_COLOR,
			error = ERROR_COLOR,
			focus = lightFocusStyle ?: FOCUS_STYLE,
			screen = SCREEN_COLOR,
			softPinLabels = softPinLabels,
		)
	}
}