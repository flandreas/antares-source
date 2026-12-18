package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.WebCanvasContext2D
import io.antarescircuit.jabbah.base.geom.WebCanvasGradient
import io.antarescircuit.jabbah.draw.view.WebDragEvent
import org.w3c.dom.events.Event
import org.w3c.dom.events.EventTarget
import kotlin.js.JsAny
import kotlin.js.JsArray
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.toDouble

internal actual fun webCanvasGetContext2d(canvas: WebCanvasElement): WebCanvasContext2D =
    js("canvas.getContext('2d')")

internal actual fun webCreateOffscreenCanvas(width: Int, height: Int): WebCanvasElement =
    js("(typeof OffscreenCanvas !== 'undefined') ? new OffscreenCanvas(width, height) : (function(){ var c = document.createElement('canvas'); c.width = width; c.height = height; return c; })()")

internal actual fun webCanvasToDataUrl(
    canvas: WebCanvasElement,
    type: String,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit,
): Unit = js(
    """{
    if (typeof canvas.toDataURL === 'function') {
        try { onSuccess(canvas.toDataURL(type)); } catch (e) { onError(String(e)); }
    } else {
        var opts = { type: type };
        if (type === 'image/jpeg') opts.quality = 0.92;
        canvas.convertToBlob(opts).then(function(blob) {
            var reader = new FileReader();
            reader.onload = function() { onSuccess(String(reader.result)); };
            reader.onerror = function() { onError('Cannot read image'); };
            reader.readAsDataURL(blob);
        }, function(e) { onError(String(e)); });
    }
    }"""
)

internal actual fun webCanvasToDataUrlSync(canvas: WebCanvasElement, type: String): String? =
    js("(typeof canvas.toDataURL === 'function') ? canvas.toDataURL(type) : null")

internal actual fun webDecodeImage(
    url: String,
    onSuccess: (WebImageSource) -> Unit,
    onError: (String) -> Unit,
): Unit = js(
    """{
    if (typeof globalThis.antaresImageDecoder === 'function') {
        globalThis.antaresImageDecoder(url).then(
            function(decoded) { onSuccess(decoded); },
            function(err) { onError(String(err)); }
        );
    } else {
        var img = new Image();
        img.crossOrigin = 'anonymous';
        img.onload = function() { onSuccess(img); };
        img.onerror = function() { onError('Cannot load image'); };
        img.src = url;
    }
    }"""
)

internal actual fun webImageNaturalWidth(img: WebImageSource): Int =
    js("Math.max(1, (img.naturalWidth !== undefined ? img.naturalWidth : img.width) | 0)")

internal actual fun webImageNaturalHeight(img: WebImageSource): Int =
    js("Math.max(1, (img.naturalHeight !== undefined ? img.naturalHeight : img.height) | 0)")

internal actual fun ctxSetFillStyleColor(ctx: WebCanvasContext2D, color: String): Unit =
    js("ctx.fillStyle = color")

internal actual fun ctxSetColor(ctx: WebCanvasContext2D, color: String): Unit =
    js("{ ctx.fillStyle = color; ctx.strokeStyle = color; }")

internal actual fun ctxSetGradient(ctx: WebCanvasContext2D, gradient: WebCanvasGradient): Unit =
    js("{ ctx.fillStyle = gradient; ctx.strokeStyle = gradient; }")

private fun jsSetStrokeNoDash(
    ctx: WebCanvasContext2D,
    width: Double,
    cap: String,
    join: String,
    miterLimit: Double,
    dashOffset: Double,
): Unit = js("{ ctx.lineWidth = width; ctx.lineCap = cap; ctx.lineJoin = join; ctx.miterLimit = miterLimit; ctx.setLineDash([]); ctx.lineDashOffset = dashOffset; }")

private fun jsSetStrokeWithDash(
    ctx: WebCanvasContext2D,
    width: Double,
    cap: String,
    join: String,
    miterLimit: Double,
    dash: JsArray<JsNumber>,
    dashOffset: Double,
): Unit = js("{ ctx.lineWidth = width; ctx.lineCap = cap; ctx.lineJoin = join; ctx.miterLimit = miterLimit; ctx.setLineDash(dash); ctx.lineDashOffset = dashOffset; }")

private fun jsNewDashArray(): JsArray<JsNumber> = js("[]")
private fun jsPushDash(arr: JsArray<JsNumber>, v: Double): Unit = js("arr.push(v)")

internal actual fun ctxSetStroke(
    ctx: WebCanvasContext2D,
    width: Double,
    cap: String,
    join: String,
    miterLimit: Double,
    dash: FloatArray?,
    dashOffset: Double,
) {
    if (dash == null || dash.isEmpty()) {
        jsSetStrokeNoDash(ctx, width, cap, join, miterLimit, dashOffset)
    } else {
        val arr = jsNewDashArray()
        for (i in dash.indices) jsPushDash(arr, dash[i].toDouble())
        jsSetStrokeWithDash(ctx, width, cap, join, miterLimit, arr, dashOffset)
    }
}

internal actual fun ctxGetLineCap(ctx: WebCanvasContext2D): String = js("String(ctx.lineCap)")

internal actual fun ctxGetLineJoin(ctx: WebCanvasContext2D): String = js("String(ctx.lineJoin)")

private fun jsGetLineDash(ctx: WebCanvasContext2D): JsArray<JsNumber> = js("ctx.getLineDash()")

internal actual fun ctxGetLineDash(ctx: WebCanvasContext2D): FloatArray {
    val arr = jsGetLineDash(ctx)
    return FloatArray(arr.length) { arr[it]!!.toDouble().toFloat() }
}

internal actual fun ctxDrawImage(ctx: WebCanvasContext2D, img: WebImageSource, x: Double, y: Double, w: Double, h: Double): Unit =
    js("ctx.drawImage(img, x, y, w, h)")

internal actual fun ctxGetImageData(ctx: WebCanvasContext2D, width: Int, height: Int): WebImageData =
    js("ctx.getImageData(0, 0, width, height)")

internal actual fun ctxPutImageData(ctx: WebCanvasContext2D, data: WebImageData): Unit =
    js("ctx.putImageData(data, 0, 0)")

internal actual fun webImageDataSetPixel(data: WebImageData, index: Int, r: Int, g: Int, b: Int): Unit =
    js("{ const d = data.data; d[index] = r; d[index + 1] = g; d[index + 2] = b; }")

internal actual fun ctxDrawCanvas(ctx: WebCanvasContext2D, canvas: WebCanvasElement, dx: Double, dy: Double): Unit =
    js("ctx.drawImage(canvas, dx, dy)")

internal actual fun ctxDrawLine(ctx: WebCanvasContext2D, x1: Double, y1: Double, x2: Double, y2: Double): Unit =
    js("{ ctx.beginPath(); ctx.moveTo(x1, y1); ctx.lineTo(x2, y2); ctx.stroke(); ctx.closePath(); }")

internal actual fun ctxDrawOval(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, h: Double, fill: Boolean): Unit =
    js("{ var k = 0.5522848, ox = (w * 0.5) * k, oy = (h * 0.5) * k, xe = x + w, ye = y + h, xm = x + w * 0.5, ym = y + h * 0.5; ctx.beginPath(); ctx.moveTo(x, ym); ctx.bezierCurveTo(x, ym - oy, xm - ox, y, xm, y); ctx.bezierCurveTo(xm + ox, y, xe, ym - oy, xe, ym); ctx.bezierCurveTo(xe, ym + oy, xm + ox, ye, xm, ye); ctx.bezierCurveTo(xm - ox, ye, x, ym + oy, x, ym); if (fill) ctx.fill(); else ctx.stroke(); ctx.closePath(); }")

internal actual fun ctxDrawRoundRect(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, h: Double, arcW: Double, arcH: Double, fill: Boolean): Unit =
    js("{ var aw = Math.min(arcW * 0.5, w * 0.5), ah = Math.min(arcH * 0.5, h * 0.5); ctx.beginPath(); ctx.moveTo(x, y + ah); ctx.lineTo(x, y + h - ah); ctx.quadraticCurveTo(x, y + h, x + aw, y + h); ctx.lineTo(x + w - aw, y + h); ctx.quadraticCurveTo(x + w, y + h, x + w, y + h - ah); ctx.lineTo(x + w, y + ah); ctx.quadraticCurveTo(x + w, y, x + w - aw, y); ctx.lineTo(x + aw, y); ctx.quadraticCurveTo(x, y, x, y + ah); if (fill) ctx.fill(); else ctx.stroke(); }")

internal actual fun ctxDrawRing(ctx: WebCanvasContext2D, x: Double, y: Double, w: Double, thickness: Double): Unit =
    js("{ var r = w * 0.5; ctx.beginPath(); ctx.arc(x + r, y + r, r, 0, 6.283185307179586, false); ctx.arc(x + r, y + r, r - thickness, 0, 6.283185307179586, true); ctx.fill(); }")

internal actual fun eventDoubleProp(event: Event, name: String): Double =
    js("Number(event[name] || 0)")

private fun jsDragEventTypes(event: WebDragEvent): JsArray<JsString>? =
    js("(event.dataTransfer && event.dataTransfer.types) ? Array.from(event.dataTransfer.types) : null")

internal actual fun dragEventTypes(event: WebDragEvent): List<String> {
    val arr = jsDragEventTypes(event) ?: return emptyList()
    return List(arr.length) { arr[it].toString() }
}

internal actual fun addEventListenerHandle(target: EventTarget, type: String, listener: (Event) -> Unit): JsAny =
    js("(function(){ var fn = function(e) { listener(e); }; target.addEventListener(type, fn); return fn; })()")

internal actual fun removeEventListenerHandle(target: EventTarget, type: String, handle: JsAny): Unit =
    js("target.removeEventListener(type, handle)")
