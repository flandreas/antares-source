package io.antarescircuit.jabbah.base.geom

interface PathSink {
	fun moveTo(x: Double, y: Double)
	fun lineTo(x: Double, y: Double)
	fun quadraticCurveTo(xc: Double, yc: Double, x1: Double, y1: Double)
	fun bezierCurveTo(xc1: Double, yc1: Double, xc2: Double, yc2: Double, x1: Double, y1: Double)
}

/**
 * A simple implementation of a [Path] to be rendered on a HTML canvas.
 */
class Path2DJs(
    boundingBox: Rectangle2D = Rectangle2D()
) : Path {

	private val entries: MutableList<Entry> = mutableListOf()

    /** ---- [Path] interface */

    override fun clone(): Path {
	    val clone = Path2DJs(Rectangle2D(_boundingBox))
	    clone.hasPoints = hasPoints
	    entries.forEach {
			clone.entries.add(Entry(it.command.clone()))
	    }
	    return clone
    }

	override fun moveTo(x: Double, y: Double): Path {
        extend(x, y)
        entries.add(Entry(MoveTo(Point2D(x, y))))
        return this
    }

    override fun moveTo(x: Int, y: Int): Path {
        extend(x.toDouble(), y.toDouble())
        entries.add(Entry(MoveTo(Point2D(x, y))))
        return this
    }

    override fun moveTo(x: Float, y: Float): Path {
        extend(x.toDouble(), y.toDouble())
        entries.add(Entry(MoveTo(Point2D(x.toDouble(), y.toDouble()))))
        return this
    }

    override fun lineTo(x: Double, y: Double): Path {
        extend(x, y)
        entries.add(Entry(LineTo(Point2D(x, y))))
        return this
    }

    override fun lineTo(x: Int, y: Int): Path {
        extend(x.toDouble(), y.toDouble())
        entries.add(Entry(LineTo(Point2D(x, y))))
        return this
    }

    override fun lineTo(x: Float, y: Float): Path {
        extend(x.toDouble(), y.toDouble())
        entries.add(Entry(LineTo(Point2D(x.toDouble(), y.toDouble()))))
        return this
    }

    override fun quadTo(x1: Double, y1: Double, x2: Double, y2: Double): Path {
        extend(x1, y1)
        extend(x2, y2)
        entries.add(Entry(QuadTo(Point2D(x1, y1), Point2D(x2, y2))))
        return this
    }

    override fun curveTo(x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double): Path {
        extend(x1, y1)
        extend(x2, y2)
        extend(x3, y3)
        entries.add(Entry(CurveTo(Point2D(x1, y1), Point2D(x2, y2), Point2D(x3, y3))))
        return this
    }

    override fun close(): Path {
        lastMoveToEntry()?.let {
            extend((it.command as MoveTo).p.x, (it.command as MoveTo).p.y)
        }
        entries.add(Entry(ClosePath()))
        return this
    }

    override fun transform(transform: AffineTransform) {
        entries.forEach { it.transform(transform) }
        hasPoints = false
        entries.forEach { entry -> entry.command.points.forEach { extend(it.x, it.y) } }
    }

    /** ---- [Shape] interface */

    private val _boundingBox: Rectangle2D = boundingBox

    // Rectangle2D.add starts over while the box is (0, 0, 0, 0), which would drop a first point at the origin
    private var hasPoints = !boundingBox.isInitial

    private fun extend(x: Double, y: Double) {
        if (hasPoints) {
            val box = _boundingBox
            val minX = kotlin.math.min(box.minX, x)
            val minY = kotlin.math.min(box.minY, y)
            box.setFrame(minX, minY, kotlin.math.max(box.maxX, x) - minX, kotlin.math.max(box.maxY, y) - minY)
        } else {
            _boundingBox.setFrame(x, y, 0.0, 0.0)
            hasPoints = true
        }
    }

    override val boundingBox: RectangularShape get() = _boundingBox

    override fun contains(x: Double, y: Double): Boolean =
        _boundingBox.contains(x, y)

    override fun contains(x: Double, y: Double, width: Double, height: Double): Boolean =
        _boundingBox.contains(x, y, width, height)

    override fun intersects(x: Double, y: Double, w: Double, h: Double): Boolean =
        _boundingBox.intersects(x, y, w, h)

    /** ---- [Path2DJs] */

    fun play(ctx: WebCanvasContext2D) {
        for (entry in entries) {
            entry.play(this, ctx)
        }
    }

    fun play(sink: PathSink) {
        for (entry in entries) {
            entry.play(this, sink)
        }
    }

    private fun lastMoveToEntry(): Entry? =
        entries.lastOrNull { it.command is MoveTo }

    private interface Command {
	    fun clone(): Command
        fun play(path: Path2DJs, ctx: WebCanvasContext2D)
        fun play(path: Path2DJs, sink: PathSink)
        fun transform(transform: AffineTransform)
        val points: List<Point2D>
    }

    private data class MoveTo(var p: Point2D) : Command {
	    override fun clone(): Command = MoveTo(p)
        override val points get() = listOf(p)
        override fun play(path: Path2DJs, ctx: WebCanvasContext2D) {
            ctx.moveTo(p.x, p.y)
        }
        override fun play(path: Path2DJs, sink: PathSink) {
            sink.moveTo(p.x, p.y)
        }
        override fun transform(transform: AffineTransform) {
            p = transform.transform(p)
        }
    }

    private data  class LineTo(var p: Point2D): Command {
	    override fun clone(): Command = LineTo(p)
        override val points get() = listOf(p)
        override fun play(path: Path2DJs, ctx: WebCanvasContext2D) {
            ctx.lineTo(p.x, p.y)
        }
        override fun play(path: Path2DJs, sink: PathSink) {
            sink.lineTo(p.x, p.y)
        }
        override fun transform(transform: AffineTransform) {
            p = transform.transform(p)
        }
    }

    private data  class QuadTo(private var controlPoint: Point2D, private var endPoint: Point2D) : Command {
	    override fun clone(): Command = QuadTo(controlPoint, endPoint)
        override val points get() = listOf(controlPoint, endPoint)
        override fun play(path: Path2DJs, ctx: WebCanvasContext2D) {
            ctx.quadraticCurveTo(controlPoint.x, controlPoint.y, endPoint.x, endPoint.y)
        }
        override fun play(path: Path2DJs, sink: PathSink) {
            sink.quadraticCurveTo(controlPoint.x, controlPoint.y, endPoint.x, endPoint.y)
        }
        override fun transform(transform: AffineTransform) {
            controlPoint = transform.transform(controlPoint)
            endPoint = transform.transform(endPoint)
        }
    }

    private data  class CurveTo(private var cp1: Point2D, private var cp2: Point2D, private var endPoint: Point2D) : Command {
	    override fun clone(): Command = CurveTo(cp1, cp2, endPoint)
        override val points get() = listOf(cp1, cp2, endPoint)
        override fun play(path: Path2DJs, ctx: WebCanvasContext2D) {
            ctx.bezierCurveTo(cp1.x, cp1.y, cp2.x, cp2.y, endPoint.x, endPoint.y)
        }
        override fun play(path: Path2DJs, sink: PathSink) {
            sink.bezierCurveTo(cp1.x, cp1.y, cp2.x, cp2.y, endPoint.x, endPoint.y)
        }

        override fun transform(transform: AffineTransform) {
            cp1 = transform.transform(cp1)
            cp2 = transform.transform(cp2)
            endPoint = transform.transform(endPoint)
        }
    }

    private class ClosePath : Command {
	    override fun clone(): Command = ClosePath()
        override val points get() = emptyList<Point2D>()
        override fun play(path: Path2DJs, ctx: WebCanvasContext2D) {
            path.lastMoveToEntry()?.let {
                ctx.lineTo((it.command as MoveTo).p.x, it.command.p.y)
            }
        }
        override fun play(path: Path2DJs, sink: PathSink) {
            path.lastMoveToEntry()?.let {
                sink.lineTo((it.command as MoveTo).p.x, it.command.p.y)
            }
        }

        override fun transform(transform: AffineTransform) {
            // empty
        }
    }

    private data class Entry (val command: Command) {

        fun play(path: Path2DJs, ctx: WebCanvasContext2D) {
            command.play(path, ctx)
        }

        fun play(path: Path2DJs, sink: PathSink) {
            command.play(path, sink)
        }

        fun transform(transform: AffineTransform) {
            command.transform(transform)
        }
    }
}