package io.antarescircuit.jabbah.draw.view

import kotlinx.browser.window
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.events.EventTarget

/**
 * Where a [CanvasJs] draws and receives input from.
 *
 * The web editor runs its engine in a worker: there, [canvas] is an `OffscreenCanvas` transferred from the page,
 * and the page forwards input to [events]. Events have the properties of DOM mouse, wheel, key and drag events
 * that [CanvasJs] reads, with `offsetX`/`offsetY` in CSS pixels relative to the canvas. Besides the DOM event types,
 * [events] receives `antares-zoom` (`factor`, `offsetX`, `offsetY`) and `antares-pan` (`dx`, `dy` in CSS pixels)
 * for touch gestures and wheel scrolling, which the page interprets.
 *
 * [htmlCanvasSurface] adapts a `<canvas>` element for code running on the page itself.
 */
external interface CanvasSurface {

	/** An `HTMLCanvasElement` or an `OffscreenCanvas`, whose size is set by [CanvasJs]. */
	val canvas: dynamic

	val events: EventTarget

	/** The size of the canvas on the page in CSS pixels. */
	val cssWidth: Double

	val cssHeight: Double

	val devicePixelRatio: Double

	val hasFocus: Boolean

	/** Called by the surface after [cssWidth], [cssHeight] or [devicePixelRatio] changed. */
	var onResize: (() -> Unit)?

	/** Sets the CSS cursor shown over the canvas. */
	fun setCursor(cursor: String)

	fun focus()
}

/**
 * A [CanvasSurface] for a `<canvas>` element on the page, as used by the viewer applications.
 * Unlike the web editor's surfaces it doesn't translate touch gestures or wheel scrolling.
 */
fun htmlCanvasSurface(element: HTMLCanvasElement): CanvasSurface {
	val surface: dynamic = js("({})")
	surface.canvas = element
	surface.events = element
	surface.onResize = null
	defineGetter(surface, "cssWidth") { element.getBoundingClientRect().width }
	defineGetter(surface, "cssHeight") { element.getBoundingClientRect().height }
	defineGetter(surface, "devicePixelRatio") { window.devicePixelRatio }
	defineGetter(surface, "hasFocus") { kotlinx.browser.document.activeElement === element }
	surface.setCursor = { cursor: String -> element.style.cursor = cursor }
	surface.focus = { element.focus() }
	if (element.tabIndex < 0) element.tabIndex = 0
	window.addEventListener("resize", { (surface.onResize as? () -> Unit)?.invoke() })
	// Pointer capture keeps mouse events coming while dragging outside the canvas
	element.addEventListener("pointerdown", { e -> element.asDynamic().setPointerCapture(e.asDynamic().pointerId) })
	element.addEventListener("mousedown", { element.focus() })
	return surface.unsafeCast<CanvasSurface>()
}

private fun defineGetter(target: dynamic, name: String, get: () -> Any?) {
	val descriptor: dynamic = js("({})")
	descriptor.get = get
	js("Object").defineProperty(target, name, descriptor)
}
