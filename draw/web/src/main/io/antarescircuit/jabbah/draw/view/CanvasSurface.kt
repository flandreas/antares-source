package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.draw.graphics.WebCanvasElement
import org.w3c.dom.events.EventTarget
import kotlin.js.JsAny

/**
 * Where a [CanvasJs] draws and receives input from.
 *
 * The web editor runs its engine in a worker: there, [canvas] is an `OffscreenCanvas` transferred from the page,
 * and the page forwards input to [events]. Events have the properties of DOM mouse, wheel, key and drag events
 * that [CanvasJs] reads, with `offsetX`/`offsetY` in CSS pixels relative to the canvas. Besides the DOM event types,
 * [events] receives `antares-zoom` (`factor`, `offsetX`, `offsetY`) and `antares-pan` (`dx`, `dy` in CSS pixels)
 * for touch gestures, wheel scrolling and Space + drag, which the page interprets.
 */
external interface CanvasSurface : JsAny {

	/** An `HTMLCanvasElement` or an `OffscreenCanvas`, whose size is set by [CanvasJs]. */
	val canvas: WebCanvasElement

	val events: EventTarget

	/** The size of the canvas on the page in CSS pixels. */
	val cssWidth: Double

	val cssHeight: Double

	val devicePixelRatio: Double

	/**
	 * CSS pixels at the top and left of the canvas covered by controls on the page (e.g. toolbars); zooming to fit
	 * keeps the content clear of them.
	 */
	val topInset: Double

	val leftInset: Double

	/** Where the canvas is on the page (CSS pixels), so that the view can stay in place when the canvas moves. */
	val pageLeft: Double

	val pageTop: Double

	val hasFocus: Boolean

	/** Called by the surface after [cssWidth], [cssHeight], [devicePixelRatio] or the other metrics changed. */
	var onResize: (() -> Unit)?

	/** Sets the CSS cursor shown over the canvas. */
	fun setCursor(cursor: String)

	fun focus()
}
