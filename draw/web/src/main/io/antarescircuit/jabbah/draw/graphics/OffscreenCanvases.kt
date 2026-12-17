package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.WebCanvasContext2D

/** Canvases that aren't shown, e.g. for exports and measuring text; they work in pages and in workers. */
object OffscreenCanvases {

	/** Creates an `OffscreenCanvas` where available, else a detached `<canvas>`. */
	fun create(width: Int, height: Int): WebCanvasElement = webCreateOffscreenCanvas(width, height)

	fun context2d(canvas: WebCanvasElement): WebCanvasContext2D = webCanvasGetContext2d(canvas)

	/** Fills the entire [ctx] rectangle with CSS color [color]. */
	fun fillRect(ctx: WebCanvasContext2D, color: String, x: Double, y: Double, width: Double, height: Double) {
		ctxSetFillStyleColor(ctx, color)
		ctx.fillRect(x, y, width, height)
	}

	/** Encodes the image of [canvas] as `data:` URL of [type], e.g. "image/png". */
	fun toDataUrl(
		canvas: WebCanvasElement,
		type: String = "image/png",
		onSuccess: (String) -> Unit,
		onError: (String) -> Unit = { onSuccess("") },
	) = webCanvasToDataUrl(canvas, type, onSuccess, onError)

	/** Synchronously encodes [canvas] as `data:` URL if supported (`HTMLCanvasElement`), else `null`. */
	fun toDataUrlSync(canvas: WebCanvasElement, type: String = "image/png"): String? =
		webCanvasToDataUrlSync(canvas, type)
}

/**
 * Decodes images for drawing on canvases: as `<img>` on a page. Workers can't decode SVG images, so a web app running
 * its engine in a worker sets `globalThis.antaresImageDecoder` to a function `(url) => Promise<ImageBitmap>`
 * that decodes them on the page.
 */
object ImageDecoding {

	fun decode(
		url: String,
		onSuccess: (WebImageSource) -> Unit,
		onError: (String) -> Unit,
	) = webDecodeImage(url, onSuccess, onError)
}
