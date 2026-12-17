package io.antarescircuit.jabbah.base.geom

import kotlin.js.JsAny

/**
 * Worker-safe external interface covering both `CanvasRenderingContext2D` and `OffscreenCanvasRenderingContext2D`.
 * Using an external interface instead of `org.w3c.dom.CanvasRenderingContext2D` avoids `instanceof CanvasRenderingContext2D`
 * checks in Kotlin/Wasm, which would throw `ReferenceError` inside a Web Worker where `CanvasRenderingContext2D` is undefined.
 */
external interface WebCanvasContext2D : JsAny {
    var font: String
    var lineWidth: Double
    var miterLimit: Double
    var lineDashOffset: Double

    fun save()
    fun restore()
    fun scale(x: Double, y: Double)
    fun rotate(angle: Double)
    fun translate(x: Double, y: Double)
    fun setTransform(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double)

    fun beginPath()
    fun closePath()
    fun moveTo(x: Double, y: Double)
    fun lineTo(x: Double, y: Double)
    fun quadraticCurveTo(cpx: Double, cpy: Double, x: Double, y: Double)
    fun bezierCurveTo(cp1x: Double, cp1y: Double, cp2x: Double, cp2y: Double, x: Double, y: Double)
    fun arc(x: Double, y: Double, radius: Double, startAngle: Double, endAngle: Double, anticlockwise: Boolean = definedExternally)
    fun rect(x: Double, y: Double, w: Double, h: Double)
    fun clip()
    fun fill()
    fun stroke()
    fun fillRect(x: Double, y: Double, w: Double, h: Double)
    fun strokeRect(x: Double, y: Double, w: Double, h: Double)
    fun fillText(text: String, x: Double, y: Double)
    fun measureText(text: String): WebTextMetrics

    fun createLinearGradient(x0: Double, y0: Double, x1: Double, y1: Double): WebCanvasGradient
    fun createRadialGradient(x0: Double, y0: Double, r0: Double, x1: Double, y1: Double, r1: Double): WebCanvasGradient
}

external interface WebCanvasGradient : JsAny {
    fun addColorStop(offset: Double, color: String)
}

external interface WebTextMetrics : JsAny {
    val width: Double
}
