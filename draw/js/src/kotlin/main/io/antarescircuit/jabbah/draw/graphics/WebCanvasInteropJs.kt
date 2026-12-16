package io.antarescircuit.jabbah.draw.graphics

import org.w3c.dom.CanvasGradient
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.DragEvent
import org.w3c.dom.events.Event
import org.w3c.dom.events.EventTarget
import kotlin.js.JsAny

private val hasOffscreenCanvas: Boolean = js("typeof OffscreenCanvas !== 'undefined'") as Boolean

internal actual fun webCanvasGetContext2d(canvas: WebCanvasElement): CanvasRenderingContext2D =
	canvas.asDynamic().getContext("2d").unsafeCast<CanvasRenderingContext2D>()

internal actual fun webCreateOffscreenCanvas(width: Int, height: Int): WebCanvasElement {
	if (hasOffscreenCanvas) {
		return js("Reflect").construct(js("OffscreenCanvas"), arrayOf(width, height)).unsafeCast<WebCanvasElement>()
	}
	val canvas = js("document.createElement('canvas')")
	canvas.width = width
	canvas.height = height
	return canvas.unsafeCast<WebCanvasElement>()
}

internal actual fun webCanvasToDataUrl(
	canvas: WebCanvasElement,
	type: String,
	onSuccess: (String) -> Unit,
	onError: (String) -> Unit,
) {
	val c = canvas.asDynamic()
	if (c.toDataURL != undefined) {
		try {
			onSuccess(c.toDataURL(type) as String)
		} catch (t: Throwable) {
			onError(t.message ?: "Cannot encode canvas")
		}
		return
	}
	val options: dynamic = js("({})")
	options.type = type
	if (type == "image/jpeg") options.quality = 0.92
	c.convertToBlob(options).then({ blob: dynamic ->
		val reader = js("new FileReader()")
		reader.onload = { onSuccess(reader.result as String) }
		reader.onerror = { onError("Cannot read image") }
		reader.readAsDataURL(blob)
	}, { err: dynamic ->
		onError(err.toString() as String)
	})
}

internal actual fun webCanvasToDataUrlSync(canvas: WebCanvasElement, type: String): String? {
	val c = canvas.asDynamic()
	if (c.toDataURL == undefined) return null
	return c.toDataURL(type) as String
}

internal actual fun webDecodeImage(
	url: String,
	onSuccess: (WebImageSource) -> Unit,
	onError: (String) -> Unit,
) {
	val decoder = js("globalThis.antaresImageDecoder")
	if (decoder != undefined && decoder != null) {
		decoder(url).then(
			{ decoded: dynamic -> onSuccess(decoded.unsafeCast<WebImageSource>()) },
			{ err: dynamic -> onError(err.toString() as String) },
		)
		return
	}
	val image = js("new Image()")
	image.crossOrigin = "anonymous"
	image.onload = { onSuccess(image.unsafeCast<WebImageSource>()) }
	image.onerror = { onError("Cannot load image") }
	image.src = url
}

internal actual fun webImageNaturalWidth(img: WebImageSource): Int {
	val d = img.asDynamic()
	val v = if (d.naturalWidth != undefined) d.naturalWidth as Int else d.width as Int
	return v.coerceAtLeast(1)
}

internal actual fun webImageNaturalHeight(img: WebImageSource): Int {
	val d = img.asDynamic()
	val v = if (d.naturalHeight != undefined) d.naturalHeight as Int else d.height as Int
	return v.coerceAtLeast(1)
}

internal actual fun ctxSetFillStyleColor(ctx: CanvasRenderingContext2D, color: String) {
	ctx.fillStyle = color
}

internal actual fun ctxSetColor(ctx: CanvasRenderingContext2D, color: String) {
	ctx.fillStyle = color
	ctx.strokeStyle = color
}

internal actual fun ctxSetGradient(ctx: CanvasRenderingContext2D, gradient: CanvasGradient) {
	ctx.fillStyle = gradient
	ctx.strokeStyle = gradient
}

internal actual fun ctxSetStroke(
	ctx: CanvasRenderingContext2D,
	width: Double,
	cap: String,
	join: String,
	miterLimit: Double,
	dash: FloatArray?,
	dashOffset: Double,
) {
	val d = ctx.asDynamic()
	d.lineWidth = width
	d.lineCap = cap
	d.lineJoin = join
	d.miterLimit = miterLimit
	d.setLineDash(if (dash == null) emptyArray<Double>() else Array(dash.size) { dash[it].toDouble() })
	d.lineDashOffset = dashOffset
}

internal actual fun ctxGetLineCap(ctx: CanvasRenderingContext2D): String = ctx.asDynamic().lineCap as String

internal actual fun ctxGetLineJoin(ctx: CanvasRenderingContext2D): String = ctx.asDynamic().lineJoin as String

internal actual fun ctxGetLineDash(ctx: CanvasRenderingContext2D): FloatArray {
	val arr = ctx.getLineDash()
	return FloatArray(arr.size) { arr[it].toFloat() }
}

internal actual fun ctxDrawImage(ctx: CanvasRenderingContext2D, img: WebImageSource, x: Double, y: Double, w: Double, h: Double) {
	ctx.asDynamic().drawImage(img, x, y, w, h)
}

internal actual fun ctxDrawCanvas(ctx: CanvasRenderingContext2D, canvas: WebCanvasElement, dx: Double, dy: Double) {
	ctx.asDynamic().drawImage(canvas, dx, dy)
}

internal actual fun ctxDrawLine(ctx: CanvasRenderingContext2D, x1: Double, y1: Double, x2: Double, y2: Double) {
	ctx.beginPath()
	ctx.moveTo(x1, y1)
	ctx.lineTo(x2, y2)
	ctx.stroke()
	ctx.closePath()
}

internal actual fun eventDoubleProp(event: Event, name: String): Double =
	(event.asDynamic()[name] as? Number)?.toDouble() ?: 0.0

internal actual fun dragEventTypes(event: DragEvent): List<String> =
	event.dataTransfer?.types?.toList() ?: emptyList()

internal actual fun addEventListenerHandle(target: EventTarget, type: String, listener: (Event) -> Unit): JsAny {
	val fn: (Event) -> Unit = { e -> listener(e) }
	target.asDynamic().addEventListener(type, fn)
	return fn.unsafeCast<JsAny>()
}

internal actual fun removeEventListenerHandle(target: EventTarget, type: String, handle: JsAny) {
	target.asDynamic().removeEventListener(type, handle)
}
