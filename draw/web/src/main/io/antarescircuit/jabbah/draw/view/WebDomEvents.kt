package io.antarescircuit.jabbah.draw.view

import kotlin.js.JsAny

/**
 * Worker-safe external interfaces for browser input events.
 * Inside a Web Worker, `MouseEvent`, `WheelEvent`, `KeyboardEvent`, and `DragEvent` globals are undefined,
 * and `engineHost.ts` dispatches plain `Event` instances with these fields attached.
 */
external interface WebDomEvent : JsAny {
    val type: String
    val defaultPrevented: Boolean
    fun preventDefault()
}

external interface WebMouseEvent : WebDomEvent {
    val offsetX: Double
    val offsetY: Double
    val detail: Int
    val button: Short
    val shiftKey: Boolean
    val ctrlKey: Boolean
    val metaKey: Boolean
    val altKey: Boolean
}

external interface WebWheelEvent : WebMouseEvent {
    val deltaX: Double
    val deltaY: Double
}

external interface WebKeyboardEvent : WebDomEvent {
    val key: String
    val shiftKey: Boolean
    val ctrlKey: Boolean
    val metaKey: Boolean
    val altKey: Boolean
}

external interface WebDragEvent : WebMouseEvent
