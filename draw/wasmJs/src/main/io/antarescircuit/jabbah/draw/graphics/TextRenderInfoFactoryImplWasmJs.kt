package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.Rectangle2D

/**
 * Headless text-metrics heuristic for WasmJs (works without an HTML canvas in both browser and Node).
 */
actual object TextRenderInfoFactoryImpl {

	actual fun measureSingleLineTextImpl(text: String, font: Font): TextRenderInfo {
		val ascent = 7.0 / 8.0 * font.size
		val descent = 1.0 / 8.0 * font.size
		val width = text.length * font.size * 0.6
		return TextRenderInfo(Rectangle2D(0.0, -ascent, width, ascent + descent), ascent)
	}
}
