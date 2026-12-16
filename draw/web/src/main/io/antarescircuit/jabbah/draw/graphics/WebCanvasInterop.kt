package io.antarescircuit.jabbah.draw.graphics

import org.w3c.dom.CanvasGradient
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.DragEvent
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

internal expect fun webCanvasGetContext2d(canvas: WebCanvasElement): CanvasRenderingContext2D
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

internal expect fun ctxSetFillStyleColor(ctx: CanvasRenderingContext2D, color: String)
internal expect fun ctxSetColor(ctx: CanvasRenderingContext2D, color: String)
internal expect fun ctxSetGradient(ctx: CanvasRenderingContext2D, gradient: CanvasGradient)
internal expect fun ctxSetStroke(
	ctx: CanvasRenderingContext2D,
	width: Double,
	cap: String,
	join: String,
	miterLimit: Double,
	dash: FloatArray?,
	dashOffset: Double,
)
internal expect fun ctxGetLineCap(ctx: CanvasRenderingContext2D): String
internal expect fun ctxGetLineJoin(ctx: CanvasRenderingContext2D): String
internal expect fun ctxGetLineDash(ctx: CanvasRenderingContext2D): FloatArray
internal expect fun ctxDrawImage(ctx: CanvasRenderingContext2D, img: WebImageSource, x: Double, y: Double, w: Double, h: Double)
internal expect fun ctxDrawCanvas(ctx: CanvasRenderingContext2D, canvas: WebCanvasElement, dx: Double, dy: Double)
internal expect fun ctxDrawLine(ctx: CanvasRenderingContext2D, x1: Double, y1: Double, x2: Double, y2: Double)

internal expect fun eventDoubleProp(event: Event, name: String): Double
internal expect fun dragEventTypes(event: DragEvent): List<String>
internal expect fun addEventListenerHandle(target: EventTarget, type: String, listener: (Event) -> Unit): JsAny
internal expect fun removeEventListenerHandle(target: EventTarget, type: String, handle: JsAny)
