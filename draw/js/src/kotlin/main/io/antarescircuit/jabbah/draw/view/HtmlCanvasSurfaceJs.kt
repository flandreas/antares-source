package io.antarescircuit.jabbah.draw.view

import kotlinx.browser.window
import org.w3c.dom.HTMLCanvasElement

/**
 * A [CanvasSurface] for a `<canvas>` element on the page, as used by the viewer applications.
 * Unlike the web editor's surfaces it doesn't translate touch gestures or wheel scrolling.
 */
fun htmlCanvasSurface(element: HTMLCanvasElement): CanvasSurface {
	val surface: dynamic = js("({})")
	surface.canvas = element
	surface.events = element
	surface.onResize = null
	surface.topInset = 0.0
	surface.leftInset = 0.0
	// The view only follows moves of the canvas on the page in the web editor
	surface.pageLeft = 0.0
	surface.pageTop = 0.0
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
