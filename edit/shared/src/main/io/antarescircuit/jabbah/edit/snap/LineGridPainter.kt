package io.antarescircuit.jabbah.edit.snap

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.ZoomPan
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.edit.GridPainter
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Paints a horizontal and a vertical line through each grid point.
 */
class LineGridPainter(private val styleProvider: StyleProvider) : GridPainter {

	companion object {
		const val NAME = "line"
	}

	/** ---- [GridPainter] interface */

	override val name: String get() = NAME

	override var distanceX: Double = 10.0

	override var distanceY: Double = 10.0

	override var zoomPan: ZoomPan? = null

	/** Paints the grid lines through [rect], given in view coordinates. */
	override fun paint(context: DrawContext, rect: Rectangle2D) {
		val oldColor = context.g.color
		context.g.color = styleProvider.getStyle(StyleType.BACKGROUND).color.foregroundColor

		val dx = distanceX * zoomPan!!.zoomFactor
		val dy = distanceY * zoomPan!!.zoomFactor

		val low: Point2D = zoomPan!!.transform.modelToView(Point2D(
			distanceX * floor(zoomPan!!.transform.viewToModelX(rect.x) / distanceX),
			distanceY * floor(zoomPan!!.transform.viewToModelY(rect.y) / distanceY)))

		val high: Point2D = zoomPan!!.transform.modelToView(Point2D(
			distanceX * ceil(zoomPan!!.transform.viewToModelX(rect.maxX) / distanceX),
			distanceY * ceil(zoomPan!!.transform.viewToModelY(rect.maxY) / distanceY)))

		// Drawn like all unzoomables in device-independent pixels, see [Unzoomable]
		val dpr = zoomPan!!.devicePixelRatio()
		var x = low.x
		while (x <= high.x) {
			context.g.drawLine(x / dpr, low.y / dpr, x / dpr, high.y / dpr)
			x += dx
		}

		var y = low.y
		while (y <= high.y) {
			context.g.drawLine(low.x / dpr, y / dpr, high.x / dpr, y / dpr)
			y += dy
		}

		context.g.color = oldColor
	}
}