package io.antarescircuit.jabbah.base.geom

import org.w3c.dom.CanvasRenderingContext2D

/**
 * A simple implementation of a [Path2 to be rendered on a HTML canvas.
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

    // Rectangle2D.add treats a single point at the origin as an empty rectangle.
    private var hasPoints = !boundingBox.isInitial

    private fun include(point: Point2D): Point2D {
        with(_boundingBox) {
            if (hasPoints) {
                val left = minOf(minX, point.x)
                val top = minOf(minY, point.y)
                setFrame(left, top, maxOf(maxX, point.x) - left, maxOf(maxY, point.y) - top)
            } else {
                setFrame(point.x, point.y, 0.0, 0.0)
                hasPoints = true
            }
        }
        return point
    }

    override fun moveTo(x: Double, y: Double): Path {
        entries.add(Entry(MoveTo(include(Point2D(x, y)))))
        return this
    }

    override fun lineTo(x: Double, y: Double): Path {
        entries.add(Entry(LineTo(include(Point2D(x, y)))))
        return this
    }

    override fun quadTo(x1: Double, y1: Double, x2: Double, y2: Double): Path {
        val control = include(Point2D(x1, y1))
        val end = include(Point2D(x2, y2))
        entries.add(Entry(QuadTo(control, end)))
        return this
    }

    override fun curveTo(x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double): Path {
        val first = include(Point2D(x1, y1))
        val second = include(Point2D(x2, y2))
        val end = include(Point2D(x3, y3))
        entries.add(Entry(CurveTo(first, second, end)))
        return this
    }

    override fun close(): Path {
        entries.add(Entry(ClosePath()))
        return this
    }

    override fun transform(transform: AffineTransform) {
        hasPoints = false
        val mapPoint: (Point2D) -> Point2D = { include(transform.transform(it)) }
        entries.forEach { it.command.transform(mapPoint) }
    }

    /** ---- [Shape] interface */

    private val _boundingBox: Rectangle2D = boundingBox

    override val boundingBox: RectangularShape get() = _boundingBox

    override fun contains(x: Double, y: Double): Boolean =
        _boundingBox.contains(x, y)

    override fun contains(x: Double, y: Double, width: Double, height: Double): Boolean =
        _boundingBox.contains(x, y, width, height)

    override fun intersects(x: Double, y: Double, w: Double, h: Double): Boolean =
        _boundingBox.intersects(x, y, w, h)

    /** ---- [Path2DJs] */

    fun play(ctx: CanvasRenderingContext2D) {
        for (entry in entries) {
            entry.play(this, ctx)
        }
    }

    private fun lastMoveToEntry(): Entry? =
        entries.lastOrNull { it.command is MoveTo }

    private interface Command {
	    fun clone(): Command
        fun play(path: Path2DJs, ctx: CanvasRenderingContext2D)
        fun transform(transform: (Point2D) -> Point2D)
    }

    private data class MoveTo(var p: Point2D) : Command {
	    override fun clone(): Command = MoveTo(p)
        override fun play(path: Path2DJs, ctx: CanvasRenderingContext2D) {
            ctx.moveTo(p.x, p.y)
        }
        override fun transform(transform: (Point2D) -> Point2D) {
            p = transform(p)
        }
    }

    private data  class LineTo(var p: Point2D): Command {
	    override fun clone(): Command = LineTo(p)
        override fun play(path: Path2DJs, ctx: CanvasRenderingContext2D) {
            ctx.lineTo(p.x, p.y)
        }
        override fun transform(transform: (Point2D) -> Point2D) {
            p = transform(p)
        }
    }

    private data  class QuadTo(private var controlPoint: Point2D, private var endPoint: Point2D) : Command {
	    override fun clone(): Command = QuadTo(controlPoint, endPoint)
        override fun play(path: Path2DJs, ctx: CanvasRenderingContext2D) {
            ctx.quadraticCurveTo(controlPoint.x, controlPoint.y, endPoint.x, endPoint.y)
        }
        override fun transform(transform: (Point2D) -> Point2D) {
            controlPoint = transform(controlPoint)
            endPoint = transform(endPoint)
        }
    }

    private data  class CurveTo(private var cp1: Point2D, private var cp2: Point2D, private var endPoint: Point2D) : Command {
	    override fun clone(): Command = CurveTo(cp1, cp2, endPoint)
        override fun play(path: Path2DJs, ctx: CanvasRenderingContext2D) {
            ctx.bezierCurveTo(cp1.x, cp1.y, cp2.x, cp2.y, endPoint.x, endPoint.y)
        }

        override fun transform(transform: (Point2D) -> Point2D) {
            cp1 = transform(cp1)
            cp2 = transform(cp2)
            endPoint = transform(endPoint)
        }
    }

    private class ClosePath : Command {
	    override fun clone(): Command = ClosePath()
        override fun play(path: Path2DJs, ctx: CanvasRenderingContext2D) {
            path.lastMoveToEntry()?.let {
                ctx.lineTo((it.command as MoveTo).p.x, it.command.p.y)
            }
        }

        override fun transform(transform: (Point2D) -> Point2D) {
            // empty
        }
    }

    private data class Entry (val command: Command) {

        fun play(path: Path2DJs, ctx: CanvasRenderingContext2D) {
            command.play(path, ctx)
        }
    }
}