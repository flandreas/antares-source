package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.WebCanvasContext2D
import io.antarescircuit.jabbah.base.geom.WebCanvasGradient
import io.antarescircuit.jabbah.draw.view.WebDragEvent
import org.w3c.dom.events.Event
import org.w3c.dom.events.EventTarget
import kotlin.js.JsAny

private val hasOffscreenCanvas: Boolean = js("typeof OffscreenCanvas !== 'undefined'") as Boolean

internal actual fun webCanvasGetContext2d(canvas: WebCanvasElement): WebCanvasContext2D =
    canvas.asDynamic().getContext("2d").unsafeCast<WebCanvasContext2D>()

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

internal actual fun ctxSetFillStyleColor(ctx: WebCanvasContext2D, color: String) {
    ctx.asDynamic().fillStyle = color
}

internal actual fun ctxSetColor(ctx: WebCanvasContext2D, color: String) {
    val d = ctx.asDynamic()
    d.fillStyle = color
    d.strokeStyle = color
}

internal actual fun ctxSetGradient(ctx: WebCanvasContext2D, gradient: WebCanvasGradient) {
    val d = ctx.asDynamic()
    d.fillStyle = gradient
    d.strokeStyle = gradient
}

internal actual fun ctxSetStroke(
    ctx: WebCanvasContext2D,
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

internal actual fun ctxGetLineCap(ctx: WebCanvasContext2D): String = ctx.asDynamic().lineCap as String

internal actual fun ctxGetLineJoin(ctx: WebCanvasContext2D): String = ctx.asDynamic().lineJoin as String

internal actual fun ctxGetLineDash(ctx: WebCanvasContext2D): FloatArray {
    val arr = ctx.asDynamic().getLineDash() as Array<Double>
    return FloatArray(arr.size) { arr[it].toFloat() }
}

internal actual fun ctxDrawImage(ctx: WebCanvasContext2D, img: WebImageSource, x: Double, y: Double, w: Double, h: Double) {
    ctx.asDynamic().drawImage(img, x, y, w, h)
}

internal actual fun ctxGetImageData(ctx: WebCanvasContext2D, width: Int, height: Int): WebImageData =
    ctx.asDynamic().getImageData(0, 0, width, height).unsafeCast<WebImageData>()

internal actual fun ctxPutImageData(ctx: WebCanvasContext2D, data: WebImageData) {
    ctx.asDynamic().putImageData(data, 0, 0)
}

internal actual fun webImageDataSetPixel(data: WebImageData, index: Int, r: Int, g: Int, b: Int) {
    val d = data.asDynamic().data
    d[index] = r
    d[index + 1] = g
    d[index + 2] = b
}

internal actual fun ctxDrawCanvas(ctx: WebCanvasContext2D, canvas: WebCanvasElement, dx: Double, dy: Double) {
    ctx.asDynamic().drawImage(canvas, dx, dy)
}

internal actual fun ctxDrawLine(ctx: WebCanvasContext2D, x1: Double, y1: Double, x2: Double, y2: Double) {
    ctx.beginPath()
    ctx.moveTo(x1, y1)
    ctx.lineTo(x2, y2)
    ctx.stroke()
    ctx.closePath()
}

internal actual fun ctxDrawOval(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, h: Double, fill: Boolean) {
    val kappa = 0.5522848
    val ox = (w / 2.0) * kappa
    val oy = (h / 2.0) * kappa
    val xe = x + w
    val ye = y + h
    val xm = x + w / 2.0
    val ym = y + h / 2.0
    ctx.beginPath()
    ctx.moveTo(x, ym)
    ctx.bezierCurveTo(x, ym - oy, xm - ox, y, xm, y)
    ctx.bezierCurveTo(xm + ox, y, xe, ym - oy, xe, ym)
    ctx.bezierCurveTo(xe, ym + oy, xm + ox, ye, xm, ye)
    ctx.bezierCurveTo(xm - ox, ye, x, ym + oy, x, ym)
    if (fill) ctx.fill() else ctx.stroke()
    ctx.closePath()
}

internal actual fun ctxDrawRoundRect(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, h: Double, arcW: Double, arcH: Double, fill: Boolean) {
    val arcWW = kotlin.math.min(arcW / 2.0, w / 2.0)
    val arcHH = kotlin.math.min(arcH / 2.0, h / 2.0)
    ctx.beginPath()
    ctx.moveTo(x, y + arcHH)
    ctx.lineTo(x, y + h - arcHH)
    ctx.quadraticCurveTo(x, y + h, x + arcWW, y + h)
    ctx.lineTo(x + w - arcWW, y + h)
    ctx.quadraticCurveTo(x + w, y + h, x + w, y + h - arcHH)
    ctx.lineTo(x + w, y + arcHH)
    ctx.quadraticCurveTo(x + w, y, x + w - arcWW, y)
    ctx.lineTo(x + arcWW, y)
    ctx.quadraticCurveTo(x, y, x, y + arcHH)
    if (fill) ctx.fill() else ctx.stroke()
}

internal actual fun ctxDrawRing(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, thickness: Double) {
    val r = w / 2.0
    ctx.beginPath()
    ctx.arc(x + r, y + r, r, 0.0, kotlin.math.PI * 2.0, false)
    ctx.arc(x + r, y + r, r - thickness, 0.0, kotlin.math.PI * 2.0, true)
    ctx.fill()
}

internal actual fun eventDoubleProp(event: Event, name: String): Double =
    (event.asDynamic()[name] as? Number)?.toDouble() ?: 0.0

internal actual fun dragEventTypes(event: WebDragEvent): List<String> {
    val types = event.asDynamic().dataTransfer?.types as? Array<String> ?: return emptyList()
    return types.toList()
}

internal actual fun addEventListenerHandle(target: EventTarget, type: String, listener: (Event) -> Unit): JsAny {
    val fn: (Event) -> Unit = { e -> listener(e) }
    target.asDynamic().addEventListener(type, fn)
    return fn.unsafeCast<JsAny>()
}

internal actual fun removeEventListenerHandle(target: EventTarget, type: String, handle: JsAny) {
    target.asDynamic().removeEventListener(type, handle)
}
