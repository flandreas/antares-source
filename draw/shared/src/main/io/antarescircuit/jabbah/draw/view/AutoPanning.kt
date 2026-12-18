package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.event.MouseAdapter
import io.antarescircuit.jabbah.base.event.MouseEvent
import io.antarescircuit.jabbah.base.event.MouseEventImpl
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Vector2D
import io.antarescircuit.jabbah.base.time.Timer
import io.antarescircuit.jabbah.draw.View

/**
 * Automatically performs a pan operation when the user drags the mouse
 * near the border of the [View].
 */
class AutoPanning(private val view: View<*>) : MouseAdapter() {

	companion object {
		private const val AUTO_PAN_TIMER_DELAY = 50
		private const val AUTO_PAN_SIZE = 10
		private const val AUTO_PAN_REGION = 50
	}

	private val timer: Timer = System.createTimer()
	private var event: MouseEvent = MouseEventImpl()

	var enabled: Boolean = true

	init {
		timer.initialize(AUTO_PAN_TIMER_DELAY) { pan() }
	}

	override fun mouseDragged(e: MouseEvent) {
		event = e
		if (isInsideSensitiveRegion(e.location)) {
			if (!timer.isRunning()) {
				start()
			}
		} else {
			if (timer.isRunning()) {
				stop()
			}
		}
	}

	fun activate() {
		if (enabled) {
			view.addMouseMotionListener(this)
		}
	}

	fun deactivate() {
		view.removeMouseMotionListener(this)
		stop()
	}

	private fun start() {
		timer.start()
	}

	private fun stop() {
		timer.stop()
	}

	private fun pan() {
		val dir = if (event.isLeftButtonDown) 1 else -1
		val panDirection = panDirection(event.location).multiply(dir * AUTO_PAN_SIZE * pixelRatio)
		view.navigator.panBy(panDirection.x.toInt(), panDirection.y.toInt())
		view.dispatchEvent(event)
	}

	/** Sizes are in screen pixels, which the view's (device pixel) coordinates are a multiple of on HiDPI displays. */
	private val pixelRatio: Double get() = (if (view.canvasInitialized) view.devicePixelRatio else 0.0).takeIf { it > 0.0 } ?: 1.0

	private fun isInsideSensitiveRegion(p: Point2D): Boolean {
		val region = AUTO_PAN_REGION * pixelRatio
		return p.x <= region || p.x > view.width - region || p.y <= region || p.y > view.height - region
	}

	private fun panDirection(p: Point2D): Vector2D =
		Vector2D(view.width / 2 - p.x, view.height / 2 - p.y).normalize
}