package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.collection.indexOfFirstOrNull
import io.antarescircuit.jabbah.base.event.PropertyOwner
import io.antarescircuit.jabbah.base.event.PropertyOwnerImpl
import io.antarescircuit.jabbah.base.geom.Dimension2D
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.draw.View

/**
 * [ViewSpace] defines the [Rectangle2D] area that is visible to the user and therefore
 * available to display content.
 *
 * The [ViewSpace] can be temporarily reduced by overlays (or similar things) being displayed
 * over the [View].
 *
 * All coordinates and sizes are expressed in the [View] coordinate system.
 *
 * Supports reductions at the top and left edges.
 */
class ViewSpace(
	viewDimension: Dimension2D,
	private val propertyOwner: PropertyOwner<Rectangle2D> = PropertyOwnerImpl()
) : PropertyOwner<Rectangle2D> by propertyOwner {

	companion object {
		const val PROP_AREA = "ViewSpace.area"
	}

	private var topReductions = mutableListOf<Int>()
	private var leftReductions = mutableListOf<Int>()

	/**
	 * Reflects the size of the [View] (e.g. the [Canvas]). Must be updated whenever
	 * the [View]'s size changes.
	 */
	var viewDimension: Dimension2D = viewDimension
		set(value) {
			if (field != value) {
				field = value
				updateArea()
			}
		}


	/**
	 * Returns the entire area of this [ViewSpace], which is [viewDimension] reduced by
	 * all sizes that have been registed using one of the "reduce" methods.
	 */
	var area: Rectangle2D = Rectangle2D(0, 0, viewDimension.widthInt, viewDimension.heightInt)
		private set

	val widthInt: Int get() = area.widthInt
	val heightInt: Int get() = area.heightInt

	init {
		propertyOwner.source = this
		updateArea()
	}

	/** Reduce the current [area] by [height] at the top of this [ViewSpace].*/
	fun reduceTop(height: Int) {
		topReductions.add(height)
		updateArea()
	}

	/** Removes a reduction previously added by [reduceTop]. */
	fun removeTopReduction(height: Int) {
		topReductions.indexOfFirstOrNull { it == height }?.let { topReductions.removeAt(it) }
		updateArea()
	}

	/** Reduce the current [area] by [width] at the left of this [ViewSpace].*/
	fun reduceLeft(width: Int) {
		leftReductions.add(width)
		updateArea()
	}

	/** Removes a reduction previously added by [reduceLeft]. */
	fun removeLeftReduction(width: Int) {
		leftReductions.indexOfFirstOrNull { it == width }?.let { leftReductions.removeAt(it) }
		updateArea()
	}

	private fun updateArea() {
		val oldValue = area
		val topReduction = topReductions.maxOrNull() ?: 0
		val leftReduction = leftReductions.maxOrNull() ?: 0
		area = Rectangle2D(leftReduction, topReduction, viewDimension.widthInt - leftReduction, viewDimension.heightInt - topReduction)
		fire(PROP_AREA, oldValue, area)
	}
}