package io.antarescircuit.antares.view.figure

import io.antarescircuit.antares.view.symbolstyle.SymbolStyle
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.draw.polyline.PolylineDrawable
import io.antarescircuit.jabbah.edit.Look.SCALE
import io.antarescircuit.jabbah.edit.figure.AbstractPathFigure
import io.antarescircuit.jabbah.edit.figure.Figure
import io.antarescircuit.jabbah.edit.model.Size
import io.antarescircuit.jabbah.edit.model.polyline.PolylineComponent

/**
 * The [SymbolStyle] figures are cloned so that the gate figures can be mirrored,
 * which involves mirroring the paths.
 */

class AndGateFigure : AbstractPathFigure(SymbolStyle.AND_PATHS[Size.LARGE]!!.clone(), TYPE) {
	companion object {
		val TYPE: String by lazy { Translations.getString("antares.figure.andShape") }
	}
}

class OrGateFigure : AbstractPathFigure(SymbolStyle.OR_PATHS[Size.LARGE]!!.clone(), TYPE) {
	companion object {
		val TYPE: String by lazy { Translations.getString("antares.figure.orShape") }
	}
}

class XorGateFigure : AbstractPathFigure(SymbolStyle.XOR_PATHS[Size.LARGE]!!.clone(), TYPE) {
	companion object {
		val TYPE: String by lazy { Translations.getString("antares.figure.xorShape") }
	}
}

class NotGateFigure : AbstractPathFigure(SymbolStyle.NOT_PATHS[Size.LARGE]!!.clone(), TYPE) {
	companion object {
		val TYPE: String by lazy { Translations.getString("antares.figure.notShape") }
	}
}

fun createMultiplexerFigure(): Figure =
	PolylineComponent(PolylineDrawable()
		.addPoint(0.0, 0.0)
		.addPoint(0.0, 12.0 * SCALE)
		.addPoint(6.0 * SCALE, 10.0 * SCALE)
		.addPoint(6.0 * SCALE, 2.0 * SCALE)
		.addPoint(0.0, 0.0))

fun createDemultiplexerFigure(): Figure =
	PolylineComponent(PolylineDrawable()
		.addPoint(0.0, 0.0)
		.addPoint(0.0, 8.0 * SCALE)
		.addPoint(6.0 * SCALE, 10.0 * SCALE)
		.addPoint(6.0 * SCALE, -2.0 * SCALE)
		.addPoint(0.0, 0.0))

fun createAluFigure(): Figure =
	PolylineComponent(PolylineDrawable()
		.addPoint(0.0, 0.0)
		.addPoint(4.0 * SCALE, 12.0 * SCALE)
		.addPoint(12.0 * SCALE, 12.0 * SCALE)
		.addPoint(16.0 * SCALE, 0.0)
		.addPoint(11.0 * SCALE, 0.0)
		.addPoint(10.0 * SCALE, 2.0 * SCALE)
		.addPoint(6.0 * SCALE, 2.0 * SCALE)
		.addPoint(5.0 * SCALE, 0.0)
		.addPoint(0.0, 0.0))

/** The upper block of CounterView, at half height with the original bottom insets. */
fun createCounterControlBlockFigure(): Figure =
	PolylineComponent(PolylineDrawable()
		.addPoint(0.0, 0.0)
		.addPoint(18.0 * SCALE, 0.0)
		.addPoint(18.0 * SCALE, 10.0 * SCALE)
		.addPoint(16.0 * SCALE, 10.0 * SCALE)
		.addPoint(16.0 * SCALE, 12.0 * SCALE)
		.addPoint(2.0 * SCALE, 12.0 * SCALE)
		.addPoint(2.0 * SCALE, 10.0 * SCALE)
		.addPoint(0.0, 10.0 * SCALE)
		.addPoint(0.0, 0.0))
