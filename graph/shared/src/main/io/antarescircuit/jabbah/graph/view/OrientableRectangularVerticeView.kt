package io.antarescircuit.jabbah.graph.view

import io.antarescircuit.jabbah.base.geom.MutableRectangularShape
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.draw.drawable.Orientable
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.graph.model.Vertice
import io.antarescircuit.jabbah.graph.view.vertice.AbstractRectangularVerticeView

/**
 * The base class for implementing rectangular views of digital components.
 *
 * The geometry of digital component views is organized by a basic model grid, which is scaled to view coordinates for
 * rendering. The geometry is therefore expressed by units of this grid instead of view coordinates.
 * @param T the type of [io.antarescircuit.jabbah.graph.model.Vertice] displayed by this view
 */
open class OrientableRectangularVerticeView<T : Vertice>(
    styleProvider: StyleProvider,
    model: T,
	rectangle: MutableRectangularShape = Rectangle2D()
) : AbstractRectangularVerticeView<T>(styleProvider, model, rectangle), Orientable {

	companion object {

		/**
		 * Transforms a width in basic model grid coordinates to view coordinates.
		 * @param value the value in basic model grid coordinates
		 * @return the transformed width in view coordinates.
		 */
		fun w(value: Int): Double = (value * Look.SCALE).toDouble()
		fun w(value: Double): Double = value * Look.SCALE
		fun w(value: Float): Double = (value * Look.SCALE).toDouble()

		fun wInt(value: Int): Int = value * Look.SCALE

		/**
		 * Transforms a height in basic model grid coordinates to view coordinates.
		 * @param value the value in basic model grid coordinates
		 * @return the transformed height in view coordinates.
		 */
		fun h(value: Int): Double = (value * Look.SCALE).toDouble()
		fun h(value: Double): Double = value * Look.SCALE
		fun h(value: Float): Double = (value * Look.SCALE).toDouble()

		fun hInt(value: Int): Int = value * Look.SCALE
	}

    /** Apply the current orientation only to ports rebuilt in unmirrored local coordinates. */
    protected fun mirrorNewPortViews(firstIndex: Int = 0) {
        if (!isHorizontallyMirrored && !isVerticallyMirrored) return
        val ports = getPortViews()
        for (index in firstIndex until ports.size) {
            if (isHorizontallyMirrored) ports[index].mirrorHorizontally(0.0)
            if (isVerticallyMirrored) ports[index].mirrorVertically(0.0)
        }
    }
}