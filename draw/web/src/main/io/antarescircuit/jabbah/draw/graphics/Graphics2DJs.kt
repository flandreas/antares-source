package io.antarescircuit.jabbah.draw.graphics

import io.antarescircuit.jabbah.base.geom.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Bridges [Graphics2D] methods to [WebCanvasContext2D] functionality on both Kotlin/JS and Kotlin/WasmJs.
 */
class Graphics2DJs(
    private val ctx: WebCanvasContext2D,
    private val requestRepaint: () -> Unit = {},
) : AbstractGraphics2D() {

	/**
	 * The area being repainted in device pixels (the coordinates without any transform), set by the canvas for
	 * partial repaints. While set, drawables outside it are culled via [getClipBounds]; `null` disables clipping.
	 */
	var deviceClip: Rectangle2D? = null

	companion object {
		// Bounded, since simulated colors (e.g. RGB LEDs) and zoomed font sizes can take unlimited values
		private const val CACHE_LIMIT = 4096
		private val colorCache = HashMap<Color, String>(64)
		private val fontCache = HashMap<Font, String>(32)

		private fun <K> HashMap<K, String>.cached(key: K, create: (K) -> String): String =
			get(key) ?: create(key).also {
				if (size >= CACHE_LIMIT) clear()
				put(key, it)
			}

		fun cachedJsColor(color: Color): String = colorCache.cached(color) { toJsColor(it) }

		private fun toJsFontStyle(font: Font): String {
			val sb = StringBuilder()
			if (font.isBold()) {
				sb.append("bold ")
			}
			if (font.isItalic()) {
				sb.append("italic ")
			}
			return sb.toString()
		}

		private fun toJsFontName(font: Font): String {
			return LogicalFontFamily.entries
				.firstOrNull { it.name == font.family.fontName }
				?.javaName
				?: LogicalFontFamily.SANS_SERIF.jsName
		}

		fun toJsFont(font: Font): String =
			fontCache.cached(font) { "${toJsFontStyle(it)} ${it.size}px ${toJsFontName(it)}" }
	}

	init {
		ctx.setTransform(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
	}

	/** ---- Path rendering methods */

	override fun beginPath() {
		ctx.beginPath()
	}

	override fun moveTo(x: Double, y: Double) {
		ctx.moveTo(x, y)
	}

	override fun lineTo(x: Double, y: Double) {
		ctx.lineTo(x, y)
	}

	override fun quadraticCurveTo(xc: Double, yc: Double, x1: Double, y1: Double) {
		ctx.quadraticCurveTo(xc, yc, x1, y1)
	}

	override fun cubicCurveTo(xc1: Double, yc1: Double, xc2: Double, yc2: Double, x1: Double, y1: Double) {
		ctx.bezierCurveTo(xc1, yc1, xc2, yc2, x1, y1)
	}

	override fun arc(x: Double, y: Double, radius: Double, startAngle: Double, endAngle: Double, anticlockwise: Boolean) {
		ctx.arc(x, y, radius, startAngle, endAngle, anticlockwise)
	}

	override fun strokePath() {
		ctx.stroke()
	}

	override fun fillPath() {
		ctx.fill()
	}

	override fun closePath() {
		ctx.closePath()
	}

	/** ---- [Graphics2D] interface */

	override val supportClipping: Boolean get() = deviceClip != null

	/** HTML canvas doesn't support to change the antialias property. */
	override var antialiasing: Boolean = true

	override fun setClipBounds(x: Int, y: Int, w: Int, h: Int) {
		// Not yet implemented
	}

	override fun setClipBounds(r: Rectangle2D?) {
		// Not yet implemented
	}

	override fun clip(x: Int, y: Int, w: Int, h: Int) {
		// Not yet implemented
	}

	/**
	 * HTML canvas doesn't provide access to the current transform yet, so keep a local
	 * [AffineTransform] and forward all changes to the rendering context.
	 */
	override var transform: AffineTransform
		get() = AffineTransformImpl(current)
		set(value) {
			current = AffineTransformImpl(value as AffineTransformImpl)
			forwardTransform()
		}

	/** The transform applied to [ctx], kept in sync by [scale], [translate], [rotate], [save] and [restore]. */
	private var current = AffineTransformImpl(m00 = 1.0, m11 = 1.0)
	private val savedTransforms = mutableListOf<AffineTransformImpl>()

	/**
	 * The fill/stroke style, stroke and font last applied to [ctx], or `null` if unknown. Assigning these canvas
	 * properties parses CSS strings, so unchanged values are not assigned again. Saved and restored with [ctx].
	 */
	private class AppliedState(var color: Color? = null, var stroke: Stroke? = null, var font: Font? = null) {
		fun copy() = AppliedState(color, stroke, font)
	}

	private var applied = AppliedState()
	private val savedStates = mutableListOf<AppliedState>()

	/** Forgets what has been applied to [ctx], e.g. after resizing the canvas, which resets the context. */
	fun resetAppliedState() {
		applied = AppliedState()
		savedStates.clear()
		savedTransforms.clear()
		current = AffineTransformImpl(m00 = 1.0, m11 = 1.0)
	}

	override var color: Color = Color(0, 0, 0, 255)
		set(value) {
			field = value
			if (applied.color == value) return
			applied.color = value
			ctxSetColor(ctx, cachedJsColor(value))
		}

	override var paint: Paint = LinearColorGradient(Point2D.ZERO, Color.BLACK, Point2D.ZERO, Color.BLACK)
		set(value) {
			when (value) {
				is Color -> color = value
				is LinearColorGradient -> {
					field = value
					applied.color = null
					ctxSetGradient(ctx, toLinearJsGradient(value))
				}
				is RadialColorGradient -> {
					field = value
					applied.color = null
					ctxSetGradient(ctx, toRadialJsGradient(value))
				}
				else -> throw IllegalArgumentException("unsupported Paint implementation")
			}
		}

	/** Strokes are drawn at least this wide (in user space), e.g. to keep lines visible in scaled-down thumbnails. */
	var minLineWidth: Double = 0.0

	override var stroke: Stroke
		get() {
			applied.stroke?.let { return it }
			return Stroke(
				width = ctx.lineWidth.toFloat(),
				cap = toLineCap(ctxGetLineCap(ctx)),
				join = toLineJoin(ctxGetLineJoin(ctx)),
				miterLimit = ctx.miterLimit.toFloat(),
				dash = ctxGetLineDash(ctx),
				dashPhase = ctx.lineDashOffset.toFloat()
			)
		}
		set(value) {
			if (applied.stroke == value) return
			applied.stroke = value
			ctxSetStroke(
				ctx,
				max(value.width.toDouble(), minLineWidth),
				fromLineCap(value.cap),
				fromLineJoin(value.join),
				value.miterLimit.toDouble(),
				value.dash,
				value.dashPhase?.toDouble() ?: 0.0,
			)
		}

	private var _font: Font? = null
	override var font: Font
		get() = _font!!
		set(value) {
			_font = value
			if (applied.font == value) return
			applied.font = value
			ctx.font = toJsFont(value)
		}

	override fun save() {
		savedStates.add(applied.copy())
		savedTransforms.add(AffineTransformImpl(current))
		ctx.save()
	}

	override fun restore() {
		applied = savedStates.removeLastOrNull() ?: AppliedState()
		savedTransforms.removeLastOrNull()?.let { current = it }
		ctx.restore()
	}

	override fun scale(sx: Double, sy: Double) {
		current.scale(sx, sy)
		ctx.scale(sx, sy)
	}

	override fun translate(tx: Double, ty: Double) {
		current.translate(tx, ty)
		ctx.translate(tx, ty)
	}

	override fun rotate(theta: Double) {
		rotationAngle += theta
		current.rotate(theta)
		ctx.rotate(theta)
	}

	override fun drawLine(x1: Int, y1: Int, x2: Int, y2: Int) {
		ctxDrawLine(ctx, x1.toDouble(), y1.toDouble(), x2.toDouble(), y2.toDouble())
	}

	override fun drawLine(x1: Double, y1: Double, x2: Double, y2: Double) {
		ctxDrawLine(ctx, x1, y1, x2, y2)
	}

	override fun drawRect(x: Int, y: Int, w: Int, h: Int) {
		ctx.strokeRect(x.toDouble() + 0.5, y.toDouble() + 0.5, w.toDouble(), h.toDouble())
	}

	override fun drawRect(x: Double, y: Double, w: Double, h: Double) {
		ctx.strokeRect(x, y, w, h)
	}

    override fun drawRoundRect(x: Int, y: Int, w: Int, h: Int, arcW: Int, arcH: Int) {
        ctxDrawRoundRect(ctx, x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble(), arcW.toDouble(), arcH.toDouble(), false)
    }

    override fun fillRect(x: Int, y: Int, w: Int, h: Int) {
        ctx.fillRect(x.toDouble() + 0.5, y.toDouble() + 0.5, w.toDouble(), h.toDouble())
    }

    override fun fillRect(x: Double, y: Double, w: Double, h: Double) {
        ctx.fillRect(x, y, w, h)
    }

    override fun fillRoundRect(x: Int, y: Int, w: Int, h: Int, arcW: Int, arcH: Int) {
        ctxDrawRoundRect(ctx, x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble(), arcW.toDouble(), arcH.toDouble(), true)
    }

    override fun drawOval(x: Double, y: Double, w: Double, h: Double) {
        ctxDrawOval(ctx, x, y, w, h, false)
    }

    override fun drawOval(x: Int, y: Int, w: Int, h: Int) {
        ctxDrawOval(ctx, x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble(), false)
    }

    override fun fillOval(x: Double, y: Double, w: Double, h: Double) {
        ctxDrawOval(ctx, x, y, w, h, true)
    }

    override fun fillOval(x: Int, y: Int, w: Int, h: Int) {
        ctxDrawOval(ctx, x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble(), true)
    }

	override fun drawPolygon(x: IntArray, y: IntArray, n: Int) {
		ctx.beginPath()
		playPolygon(x, y, n)
		ctx.stroke()
	}

	override fun fillPolygon(x: IntArray, y: IntArray, n: Int) {
		ctx.beginPath()
		playPolygon(x, y, n)
		ctx.fill()
	}

	private fun playPolygon(x: IntArray, y: IntArray, n: Int) {
		ctx.moveTo(x[0].toDouble(), y[0].toDouble())
		for (i in 1 until n) {
			ctx.lineTo(x[i].toDouble(), y[i].toDouble())
		}
		ctx.closePath()
	}

	override fun drawDot(x: Int, y: Int) {
		fillRect(x, y, 1, 1)
	}

    override fun draw(shape: Shape) {
        when (shape) {
            is Path2DJs -> drawPath(shape)
            is Ellipse2D -> ctxDrawOval(ctx, shape.x, shape.y, shape.width, shape.height, false)
            is RoundRectangle2D -> ctxDrawRoundRect(ctx, shape.x, shape.y, shape.width, shape.height, shape.arcW, shape.arcH, false)
            is Ring2D -> ctxDrawRing(ctx, shape.x, shape.y, shape.width, shape.thickness)
            else -> super.draw(shape)
        }
    }

    override fun fill(shape: Shape) {
        when (shape) {
            is Path2DJs -> fillPath(shape)
            is Ellipse2D -> ctxDrawOval(ctx, shape.x, shape.y, shape.width, shape.height, true)
            is RoundRectangle2D -> ctxDrawRoundRect(ctx, shape.x, shape.y, shape.width, shape.height, shape.arcW, shape.arcH, true)
            is Ring2D -> ctxDrawRing(ctx, shape.x, shape.y, shape.width, shape.thickness)
            else -> super.fill(shape)
        }
    }

	override fun getClipBounds(): Rectangle2D? = deviceClip?.let { getClipBounds(Rectangle2D()) }

	/** Returns the clip in the current user space, i.e. [deviceClip] mapped back through [transform]. */
	override fun getClipBounds(r: Rectangle2D): Rectangle2D {
		val clip = deviceClip ?: return r.also { it.setFrame(0.0, 0.0, 0.0, 0.0) }
		val t = current
		val a = t.inverseTransform(Point2D(clip.x, clip.y))
		val b = t.inverseTransform(Point2D(clip.x + clip.width, clip.y + clip.height))
		if (t.shearX == 0.0 && t.shearY == 0.0) {
			r.setFrame(min(a.x, b.x), min(a.y, b.y), abs(b.x - a.x), abs(b.y - a.y))
		} else {
			val c = t.inverseTransform(Point2D(clip.x + clip.width, clip.y))
			val d = t.inverseTransform(Point2D(clip.x, clip.y + clip.height))
			val x1 = minOf(a.x, b.x, c.x, d.x)
			val y1 = minOf(a.y, b.y, c.y, d.y)
			r.setFrame(x1, y1, maxOf(a.x, b.x, c.x, d.x) - x1, maxOf(a.y, b.y, c.y, d.y) - y1)
		}
		return r
	}

	override fun drawString(s: String, x: Int, y: Int) {
		ctx.fillText(s, x.toDouble(), y.toDouble())
	}

	override fun drawImage(image: Image, x: Int, y: Int) {
		when (image) {
			is EmbeddedImageJs -> {
				val decoded = image.image
				if (image.isLoaded && decoded != null) {
					// Draw at the image's size, which may be derived from its data (e.g. SVGs without intrinsic size)
					ctxDrawImage(ctx, decoded, x.toDouble(), y.toDouble(), image.width.toDouble(), image.height.toDouble())
				} else {
					image.whenLoaded(requestRepaint)
				}
			}
			is RasterImageJs -> image.canvas()?.let { ctxDrawCanvas(ctx, it, x.toDouble(), y.toDouble()) }
			else -> throw IllegalArgumentException("unsupported image type ${image::class.simpleName}")
		}
	}

	/** ---- [Graphics2DJs] */

    private fun toLinearJsGradient(gradient: LinearColorGradient): WebCanvasGradient {
        val jsGradient = ctx.createLinearGradient(gradient.p1.x, gradient.p1.y, gradient.p2.x, gradient.p2.y)
        jsGradient.addColorStop(0.0, cachedJsColor(gradient.color1))
        jsGradient.addColorStop(1.0, cachedJsColor(gradient.color2))
        return jsGradient
    }

    private fun toRadialJsGradient(gradient: RadialColorGradient): WebCanvasGradient {
		val jsGradient = ctx.createRadialGradient(gradient.center.x, gradient.center.y, 0.0, gradient.center.x, gradient.center.y, gradient.radius.toDouble())
		jsGradient.addColorStop(0.0, cachedJsColor(gradient.centerColor))
		jsGradient.addColorStop(1.0, cachedJsColor(gradient.perimeterColor))
		return jsGradient
	}

	private fun forwardTransform() {
		val matrix = current.getMatrix()
		ctx.setTransform(matrix[0], matrix[1], matrix[2], matrix[3], matrix[4], matrix[5])
	}

	private fun toLineCap(cap: String): LineCap = when (cap) {
		"butt" -> LineCap.BUTT
		"round" -> LineCap.ROUND
		"square" -> LineCap.SQUARE
		else -> throw IllegalArgumentException("unknown cap $cap")
	}

	private fun fromLineCap(cap: LineCap): String = when (cap) {
		LineCap.BUTT -> "butt"
		LineCap.ROUND -> "round"
		LineCap.SQUARE -> "square"
	}

	private fun toLineJoin(join: String): LineJoin = when (join) {
		"miter" -> LineJoin.MITER
		"round" -> LineJoin.ROUND
		"bevel" -> LineJoin.BEVEL
		else -> throw IllegalArgumentException("unknown join $join")
	}

	private fun fromLineJoin(join: LineJoin): String = when (join) {
		LineJoin.MITER -> "miter"
		LineJoin.ROUND -> "round"
		LineJoin.BEVEL -> "bevel"
	}

	private fun drawPath(path: Path2DJs) {
		ctx.beginPath()
		path.play(ctx)
		ctx.stroke()
		ctx.closePath()
	}

	private fun fillPath(path: Path2DJs) {
		ctx.beginPath()
		path.play(ctx)
		ctx.fill()
		ctx.closePath()
	}
}
