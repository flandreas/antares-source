package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.event.PropertyChangeListener
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.base.geom.RectangularShape
import io.antarescircuit.jabbah.base.time.Timer
import io.antarescircuit.jabbah.draw.Canvas
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.View
import io.antarescircuit.jabbah.draw.ViewPainter
import kotlin.math.ceil
import kotlin.math.floor

/**
 * [InvalidatableViewPainter] keeps track of all invalidated areas and repaints only those.
 *
 * Separate areas are repainted separately (up to [MAX_REGIONS]), so that e.g. two lamps changing at opposite ends
 * of a circuit don't repaint everything between them.
 */
class InvalidatableViewPainter(val view: View<*>) : ViewPainter {

	companion object {
		/** The number of repaints per second.*/
		private const val REPAINT_FREQUENCY = 50

		/** More separate areas than this are merged into one. */
		private const val MAX_REGIONS = 32

		/**
		 * Monotonic counter bumped each time dirty regions are flushed to the canvas. Views use this with
		 * [currentPendingEpoch] to coalesce repeated simulation invalidations within a single repaint interval.
		 */
		private var paintEpoch: Int = 1
		private var pendingPainters: Int = 0

		/** Returns the active repaint epoch (> 0) while a dirty-region repaint is scheduled, or `0` otherwise. */
		val currentPendingEpoch: Int
			get() = if (pendingPainters > 0) paintEpoch else 0
	}

	/** The invalid areas in model coordinate space, not overlapping each other. */
	private val dirtyRegions = mutableListOf<Rectangle2D>()

	/** The bounding box of all invalid areas in model coordinate space.*/
	val dirtyRegion: Rectangle2D?
		get() = dirtyRegions.fold<Rectangle2D, Rectangle2D?>(null) { union, r -> union?.also { it.add(r) } ?: Rectangle2D(r) }

	/** If set, indicates that the entire [View] is dirty, in which case [dirtyRegion] is overwritten.*/
	private var dirtyView: Boolean = false

	private var timerPending: Boolean = false

	private val timer: Timer = System.createTimer()

	/**
	 * Kept and updated on every view size change to avoid instantiation in every repaint cycle.
	 */
	private var viewBottomRight: Point2D = Point2D(view.width, view.height)

	private val viewDimensionListener: PropertyChangeListener<Any> = PropertyChangeListener {
		if (it.name == Canvas.PROP_DIMENSION) {
			viewBottomRight = Point2D(view.width, view.height)
		}
	}

	private val viewListener = PropertyChangeListener<Any> {
		if (it.name == View.PROP_CANVAS) {
			view.canvas.addPropertyChangeListener(viewDimensionListener)
		}
	}

	init {
		view.addPropertyChangeListener(viewListener)

		timer.initialize(1000 / REPAINT_FREQUENCY, repeats = false) {
			timer.stop()
			System.invokeLater {
				repaintDirtyRegion()
			}
		}
	}

	override fun dispose() {
		if (timerPending) {
			timerPending = false
			pendingPainters = (pendingPainters - 1).coerceAtLeast(0)
		}
		view.removePropertyChangeListener(viewListener)
		view.canvas.removePropertyChangeListener(viewDimensionListener)
	}

	/** ---- [ViewPainter] interface */

	override fun repaintView() {
		startTimerIfNeeded()
	}

	override fun paintView(context: DrawContext) {
		view.draw(context)
	}

	override fun invalidateRegion(region: RectangularShape?) {
		if (region == null) {
			dirtyView = true
		} else {
			if (!dirtyView) addDirtyRegion(Rectangle2D(region))
		}
	}

	/** ---- [InvalidatableViewPainter] */

	/** Adds [region], merging it with the areas it overlaps; merges everything if there are too many areas. */
	private fun addDirtyRegion(region: Rectangle2D) {
		var merged = region
		var i = 0
		while (i < dirtyRegions.size) {
			if (dirtyRegions[i].intersects(merged)) {
				merged = merged.add(dirtyRegions.removeAt(i)) as Rectangle2D
				i = 0
			} else {
				i++
			}
		}
		dirtyRegions.add(merged)
		if (dirtyRegions.size > MAX_REGIONS) {
			val all = dirtyRegion!!
			dirtyRegions.clear()
			dirtyRegions.add(all)
		}
	}

	private fun repaintDirtyRegion() {
		if (timerPending) {
			timerPending = false
			pendingPainters = (pendingPainters - 1).coerceAtLeast(0)
		}
		paintEpoch++
		if (dirtyView) {
			view.repaint(0, 0, view.width, view.height)
		} else if (dirtyRegions.isEmpty()) {
			// A redraw was requested without invalidating anything specific
			view.repaint(0, 0, viewBottomRight.xInt, viewBottomRight.yInt)
		} else {
			dirtyRegions.forEach { region ->
				val p1 = view.modelToView(Point2D(region.minX, region.minY))
				val p2 = view.modelToView(Point2D(region.maxX, region.maxY))
				val x1 = floor(p1.x).toInt()
				val y1 = floor(p1.y).toInt()
				val x2 = ceil(p2.x).toInt()
				val y2 = ceil(p2.y).toInt()
				view.repaint(x1 - 1, y1 - 1, x2 - x1 + 2, y2 - y1 + 2)
			}
		}
		dirtyRegions.clear()
		dirtyView = false
	}

	private fun startTimerIfNeeded() {
		if (!timer.isRunning()) {
			if (!timerPending) {
				timerPending = true
				pendingPainters++
			}
			timer.start()
		}
	}
}