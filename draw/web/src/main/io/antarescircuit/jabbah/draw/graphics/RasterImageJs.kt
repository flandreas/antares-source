package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.WebCanvasContext2D

/**
 * A [RasterImage] on the web: pixels are written to an `ImageData` and copied to an offscreen canvas when drawn
 * (see [Graphics2DJs.drawImage]). Like the JVM image it starts opaque black. The pixel buffer is only allocated on
 * the first write, as e.g. a Video RAM creates its image on every resize while editing but only draws it while
 * simulating.
 */
class RasterImageJs(override val width: Int, override val height: Int) : RasterImage {

	private var canvas: WebCanvasElement? = null
	private var ctx: WebCanvasContext2D? = null
	private var data: WebImageData? = null

	/** `true` if [data] has pixels not yet copied to [canvas]. */
	private var dirty = false

	override fun setColor(x: Int, y: Int, color: Color) {
		if (x < 0 || y < 0 || x >= width || y >= height) return
		val d = data ?: allocate().also { data = it }
		webImageDataSetPixel(d, (y * width + x) * 4, color.red, color.green, color.blue)
		dirty = true
	}

	/** Returns the canvas with the current pixels, `null` if the image is empty. */
	internal fun canvas(): WebCanvasElement? {
		if (width <= 0 || height <= 0) return null
		val c = canvas ?: allocateCanvas()
		if (dirty) {
			data?.let { ctxPutImageData(ctx!!, it) }
			dirty = false
		}
		return c
	}

	private fun allocateCanvas(): WebCanvasElement {
		val c = OffscreenCanvases.create(width, height)
		val context = OffscreenCanvases.context2d(c)
		OffscreenCanvases.fillRect(context, "#000", 0.0, 0.0, width.toDouble(), height.toDouble())
		canvas = c
		ctx = context
		return c
	}

	private fun allocate(): WebImageData {
		if (canvas == null) allocateCanvas()
		return ctxGetImageData(ctx!!, width, height)
	}
}
