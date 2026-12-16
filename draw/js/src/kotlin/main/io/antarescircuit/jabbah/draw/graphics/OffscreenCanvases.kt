package io.antarescircuit.jabbah.draw.graphics

import org.w3c.dom.CanvasRenderingContext2D
import kotlin.js.Promise

/** Canvases that aren't shown, e.g. for exports and measuring text; they work in pages and in workers. */
object OffscreenCanvases {

	private val hasOffscreenCanvas: Boolean = js("typeof OffscreenCanvas !== 'undefined'") as Boolean

	/** Creates an `OffscreenCanvas` where available, else a detached `<canvas>`. */
	fun create(width: Int, height: Int): dynamic {
		if (hasOffscreenCanvas) return js("Reflect").construct(js("OffscreenCanvas"), arrayOf(width, height))
		val canvas = js("document.createElement('canvas')")
		canvas.width = width
		canvas.height = height
		return canvas
	}

	fun context2d(canvas: dynamic): CanvasRenderingContext2D = canvas.getContext("2d").unsafeCast<CanvasRenderingContext2D>()

	/** Encodes the image of [canvas] as `data:` URL of [type], e.g. "image/png". */
	fun toDataUrl(canvas: dynamic, type: String = "image/png"): Promise<String> {
		if (canvas.toDataURL != undefined) return Promise.resolve(canvas.toDataURL(type) as String)
		val options: dynamic = js("({})")
		options.type = type
		if (type == "image/jpeg") options.quality = 0.92
		return (canvas.convertToBlob(options) as Promise<dynamic>).then<Any?> { blob: dynamic -> readAsDataUrl(blob) }.unsafeCast<Promise<String>>()
	}

	private fun readAsDataUrl(blob: dynamic): Promise<String> = Promise { resolve, reject ->
		val reader = js("new FileReader()")
		reader.onload = { resolve(reader.result as String) }
		reader.onerror = { reject(Error("Cannot read image")) }
		reader.readAsDataURL(blob)
	}
}

/**
 * Decodes images for drawing on canvases: as `<img>` on a page. Workers can't decode SVG images, so a web app running
 * its engine in a worker sets `globalThis.antaresImageDecoder` to a function `(url) => Promise<ImageBitmap>`
 * that decodes them on the page.
 */
object ImageDecoding {

	fun decode(url: String): Promise<dynamic> {
		val decoder = js("globalThis.antaresImageDecoder")
		if (decoder != undefined && decoder != null) return decoder(url).unsafeCast<Promise<dynamic>>()
		return Promise { resolve, reject ->
			val image = js("new Image()")
			// Preserve CORS checks and allow drawing cross-origin images to an exportable canvas.
			image.crossOrigin = "anonymous"
			image.onload = { resolve(image) }
			image.onerror = { reject(Error("Cannot load image")) }
			image.src = url
		}
	}
}
