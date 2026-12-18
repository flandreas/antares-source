package io.antarescircuit.jabbah.draw

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.view.ZoomedPointTranslation

/**
 * Provides navigation methods such as zooming and panning in a [View].
 *
 * Supports zooming at an arbitrary location in the [View], or by default at the
 * [View]'s center.
 */
interface ViewNavigator {

    /**
     * Sets zoom factor and pan such that model coordinates and view coordinates are the same.
     * Mainly used for testing.
     */
    fun reset()

	/**
	 * Creates a new [ViewTransformation] for the specified zoom factor, using
	 * the [View]'s current pan offset.
	 */
	fun createTransformation(zoomFactor: Double): ViewTransformation

	/**
	 * Navigates the [View] such that a [Point2D] in model space seems to be translated
	 * to a destination [Point2D] in view space.
	 */
	fun translate(translation: ZoomedPointTranslation)

    /**
     * Sets the factor by which the [View] zooms the displayed [Drawable]s.
     *
     * A zoom factor of 1.0 represents no zooming (100%). Zoom factors smaller than 1.0 result in drawings that are
     * displayed smaller than normal. For example, a zoom factor of 0.5 displays the drawing in half the original size.
     * @param zoomFactor the new zoom factor, where 1.0 represents unzoomed views
     * @param zoomLocation the location (in view space) where zooming is applied,
     * or `null` if zooming is to be applied at the [View]'s center
     * @throws IllegalArgumentException if zoomFactor is smaller than or equal to 0
     */
    fun setZoomFactor(zoomFactor: Double, zoomLocation: Point2D? = null)

    /**
     * Multiplies the zoom factor by the given factor.
     * Does nothing if not in valid range as defined by [View.PROP_MIN_ZOOM_FACTOR] and [View.PROP_MAX_ZOOM_FACTOR]
     *
     * @param factor the factor by which the current zoom factor is multiplied
     * @param zoomLocation the location (in view space) where zooming is applied,
     * or `null` if zooming is to be applied at the [View]'s center
     */
    fun multiplyZoomFactor(factor: Double, zoomLocation: Point2D? = null)

    /** Pans the [View] by the given delta offset.*/
    fun panBy(dx: Int, dy: Int)

    /**
     * Sets the coordinates of the [View] to be displayed at the upper left-hand corner of the view.
     * @param p the new location of the pan origin.
     */
    fun setPanOrigin(p: Point2D)

    /** Pans to the center of the [View]'s content by maintaining the current zoom factor. */
    fun panCenter()

	/** Pans to the center of the [View]'s content while applying the system's default zoom factor */
	fun panCenterDefault()

    /**
     * Pans to the center of the [View]'s content while applying the specified zoom factor.
     * @param zoomFactor the new zoom factor.
     */
    fun panCenter(zoomFactor: Double)

    /** Zooms and centers the [View] so that the [Drawable]s entirely fill the available space. */
    fun fit()

    /**
     * Zooms and centers the [View] so that the current [Drawable]s entirely fill the available space,
     * but avoids to set the zoom factor to more than 100% if not necessary in order to see everything.
     */
    fun fitMaxNormal()

	fun calculateFixMaxNormalZoomFactor(): Double

    fun isZoomFactorInValidRange(zoomFactor: Double): Boolean

	/** The largest zoom factor, including the canvas' device pixel ratio like [View.zoomFactor]. */
	val maxZoomFactor: Double
}