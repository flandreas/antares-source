package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.geom.AffineTransform
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.View
import io.antarescircuit.jabbah.draw.ViewNavigator
import io.antarescircuit.jabbah.draw.ViewTransformation
import io.antarescircuit.jabbah.draw.ZoomPan
import kotlin.math.min

/**
 * A default implementation of the [ViewNavigator] interface.
 */
class ViewNavigatorImpl(
	private val view: View<*>,
	private val affineTransformFactory: () -> AffineTransform,
	private val properties: Properties = BaseModule.properties
) : ViewNavigator {

	private companion object {

		val LOG by logger(ViewNavigatorImpl::class)

		/**
		 * The number of pixels (in view space) to be left free on each side of the View when calculating
		 * the fitting zoom factor.
		 */
		const val FIT_ZOOM_INSET: Int = 20
	}

	private val defaultZoomFactor: Double get() = properties.getFloat(View.PROP_DEFAULT_ZOOM_FACTOR).toDouble()

	/** Zoom factors include the device pixel ratio, so the limits do too: they are the same on every display. */
	private val pixelRatio: Double get() = (if (view.canvasInitialized) view.canvas.devicePixelRatio else 0.0).takeIf { it > 0.0 } ?: 1.0

	private val minZoomFactor: Double get() = BaseModule.properties.getFloat(View.PROP_MIN_ZOOM_FACTOR) * pixelRatio

	override val maxZoomFactor: Double get() = BaseModule.properties.getFloat(View.PROP_MAX_ZOOM_FACTOR) * pixelRatio

	private val effDefaultZoomFactor: Double get() = defaultZoomFactor * view.canvas.devicePixelRatio

	/** ---- [ViewNavigator] interface */

	override fun reset() {
		view.transformation = createTransformation(ZoomPan())
	}

	override fun createTransformation(zoomFactor: Double): ViewTransformation =
		createTransformation(ZoomPan(view, zoomFactor, view.zoomPan.panOrigin, view::devicePixelRatio))

	private fun createTransformation(zoomPan: ZoomPan): ViewTransformation =
		ViewTransformation(
			zoomPan,
			affineTransformFactory.invoke().apply {
				scale(zoomPan.zoomFactor, zoomPan.zoomFactor)
				translate(zoomPan.panOrigin.negate)
			}
	)

	override fun setZoomFactor(zoomFactor: Double, zoomLocation: Point2D?) {
		val effZoomLocation = zoomLocation ?: view.center

		if (!isZoomFactorInValidRange(zoomFactor) && !(zoomFactor > view.zoomFactor && zoomFactor <= maxZoomFactor)) {
			return
		}

		val zoomLocationBeforeM = view.viewToModel(effZoomLocation)
		val zoomLocationAfterM = view.viewToModel(effZoomLocation, zoomFactor)
		val offset = zoomLocationBeforeM.subtract(zoomLocationAfterM)

		val zoomPan = ZoomPan(view, zoomFactor, view.zoomPan.panOrigin.add(offset), view::devicePixelRatio)
		view.transformation = createTransformation(zoomPan)
	}

	override fun translate(translation: ZoomedPointTranslation) {
		val locationAfterZoomV = translation.modelPoint.multiply(translation.zoomFactor)
		val offsetV = translation.viewPoint.subtract(locationAfterZoomV)
		val offsetM = offsetV.multiply(1 / translation.zoomFactor).negate

		val zoomPan = ZoomPan(view, translation.zoomFactor, offsetM, view::devicePixelRatio)

		view.transformation = createTransformation(zoomPan)
	}

	override fun multiplyZoomFactor(factor: Double, zoomLocation: Point2D?) {
		val zoomFactor = view.zoomFactor * factor
		if (isZoomFactorInValidRange(zoomFactor) || (factor > 1.0 && zoomFactor <= maxZoomFactor)) {
			setZoomFactor(zoomFactor, zoomLocation)
		}
	}

	override fun panBy(dx: Int, dy: Int) {
		setZoomPan(
			ZoomPan(
				view,
				view.zoomFactor,
				Point2D(
					view.zoomPan.panOrigin.x - dx / view.zoomFactor,
					view.zoomPan.panOrigin.y - dy / view.zoomFactor),
				view::devicePixelRatio
			)
		)
	}

	override fun setPanOrigin(p: Point2D) {
		setZoomPan(ZoomPan(view, view.zoomPan.zoomFactor, p, view::devicePixelRatio))
	}

	private fun setZoomPan(zoomPan: ZoomPan) {
		view.transformation = createTransformation(zoomPan)
	}

	override fun panCenter() {
		panCenter(view.zoomFactor)
	}

	override fun panCenterDefault() {
		panCenter(effDefaultZoomFactor)
	}

	override fun panCenter(zoomFactor: Double) {
		if (isZoomFactorInValidRange(zoomFactor)) {
			setZoomPan(ZoomPan(view, zoomFactor, calculateContentCenterPan(zoomFactor), view::devicePixelRatio))
		}
	}

	override fun fit() {
		val rawZoom = calculateFitZoomFactor()
		if (rawZoom.isFinite() && rawZoom > 0.0) {
			val zoomFactor = rawZoom.coerceIn(1e-5, maxZoomFactor)
			setZoomPan(ZoomPan(view, zoomFactor, calculateContentCenterPan(zoomFactor), view::devicePixelRatio))
		}
	}

	override fun fitMaxNormal() {
		val rawZoom = calculateFixMaxNormalZoomFactor()
		if (rawZoom.isFinite() && rawZoom > 0.0) {
			val zoomFactor = rawZoom.coerceIn(1e-5, maxZoomFactor)
			setZoomPan(ZoomPan(view, zoomFactor, calculateContentCenterPan(zoomFactor, fixMaxNormal = true), view::devicePixelRatio))
		}
	}

	override fun calculateFixMaxNormalZoomFactor(): Double =
		min(effDefaultZoomFactor, calculateFitZoomFactor())

	override fun isZoomFactorInValidRange(zoomFactor: Double): Boolean =
		zoomFactor in minZoomFactor..maxZoomFactor

	/** ---- [ViewNavigatorImpl] */

	private fun calculateContentCenterPan(zoomFactor: Double, fixMaxNormal: Boolean = false): Point2D {
		val bounds = view.contentBounds
		var newCenter = view
			.modelToView(Point2D(bounds.main.centerX, bounds.main.centerY), zoomFactor)
		// Centered in the space not covered by overlays
		val area = view.space.area
		val targetX = area.minX + area.width / 2.0
		val targetY = area.minY + area.height / 2.0

		if (fixMaxNormal) {
			// Content taller than the space starts at its top instead (where the content's top is once centered)
			val centeredTop = view.modelToView(Point2D(0.0, bounds.main.minY), zoomFactor).y - newCenter.y + targetY
			val overlapY = area.minY + FIT_ZOOM_INSET - centeredTop
			if (overlapY > 0) {
				newCenter = newCenter.subtract(Point2D(0.0, overlapY))
			}
		}

		val result = Point2D(
			view.zoomPan.panOrigin.x + (newCenter.x - targetX) / zoomFactor,
			view.zoomPan.panOrigin.y + (newCenter.y - targetY) / zoomFactor)

		LOG.trace("center Pan for content $bounds in view ${view.canvas.dimension} is $result")

		return result
	}

	private fun calculateFitZoomFactor(): Double {
		val bounds = view.contentBounds.total
		if (bounds.width == 0.0 || bounds.height == 0.0) {
			return effDefaultZoomFactor
		}
		if (view.space.area.widthInt == 0 || view.space.area.heightInt == 0) {
			return effDefaultZoomFactor
		}

		return min(
			(view.space.area.widthInt - 2 * FIT_ZOOM_INSET) / bounds.width,
			(view.space.area.heightInt - 2 * FIT_ZOOM_INSET) / bounds.height)
	}
}