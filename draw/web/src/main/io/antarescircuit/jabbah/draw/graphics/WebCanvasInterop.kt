package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.WebCanvasContext2D
import io.antarescircuit.jabbah.base.geom.WebCanvasGradient
import io.antarescircuit.jabbah.draw.view.WebDragEvent
import org.w3c.dom.events.Event
import org.w3c.dom.events.EventTarget
import kotlin.js.JsAny

/** A `<canvas>` or `OffscreenCanvas` in JS/Wasm. */
external interface WebCanvasElement : JsAny {
    var width: Int
    var height: Int
}

/** A decoded browser image (`HTMLImageElement` or `ImageBitmap`). */
external interface WebImageSource : JsAny

/** An `ImageData` of a canvas. */
external interface WebImageData : JsAny

internal expect fun webCanvasGetContext2d(canvas: WebCanvasElement): WebCanvasContext2D
internal expect fun webCreateOffscreenCanvas(width: Int, height: Int): WebCanvasElement
internal expect fun webCanvasToDataUrl(
    canvas: WebCanvasElement,
    type: String,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit,
)
internal expect fun webCanvasToDataUrlSync(canvas: WebCanvasElement, type: String): String?

internal expect fun webDecodeImage(
    url: String,
    onSuccess: (WebImageSource) -> Unit,
    onError: (String) -> Unit,
)
internal expect fun webImageNaturalWidth(img: WebImageSource): Int
internal expect fun webImageNaturalHeight(img: WebImageSource): Int

internal expect fun ctxSetFillStyleColor(ctx: WebCanvasContext2D, color: String)
internal expect fun ctxSetColor(ctx: WebCanvasContext2D, color: String)
internal expect fun ctxSetGradient(ctx: WebCanvasContext2D, gradient: WebCanvasGradient)
internal expect fun ctxSetStroke(
    ctx: WebCanvasContext2D,
    width: Double,
    cap: String,
    join: String,
    miterLimit: Double,
    dash: FloatArray?,
    dashOffset: Double,
)
internal expect fun ctxGetLineCap(ctx: WebCanvasContext2D): String
internal expect fun ctxGetLineJoin(ctx: WebCanvasContext2D): String
internal expect fun ctxGetLineDash(ctx: WebCanvasContext2D): FloatArray
internal expect fun ctxDrawImage(ctx: WebCanvasContext2D, img: WebImageSource, x: Double, y: Double, w: Double, h: Double)
internal expect fun ctxGetImageData(ctx: WebCanvasContext2D, width: Int, height: Int): WebImageData
internal expect fun ctxPutImageData(ctx: WebCanvasContext2D, data: WebImageData)
internal expect fun webImageDataSetPixel(data: WebImageData, index: Int, r: Int, g: Int, b: Int)
internal expect fun ctxDrawCanvas(ctx: WebCanvasContext2D, canvas: WebCanvasElement, dx: Double, dy: Double)
internal expect fun ctxDrawLine(ctx: WebCanvasContext2D, x1: Double, y1: Double, x2: Double, y2: Double)
internal expect fun ctxDrawOval(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, h: Double, fill: Boolean)
internal expect fun ctxDrawRoundRect(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, h: Double, arcW: Double, arcH: Double, fill: Boolean)
internal expect fun ctxDrawRing(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, thickness: Double)

internal expect fun eventDoubleProp(event: Event, name: String): Double
internal expect fun dragEventTypes(event: WebDragEvent): List<String>
internal expect fun addEventListenerHandle(target: EventTarget, type: String, listener: (Event) -> Unit): JsAny
internal expect fun removeEventListenerHandle(target: EventTarget, type: String, handle: JsAny)
