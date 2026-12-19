package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.event.*
import io.antarescircuit.jabbah.base.geom.Dimension2D
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.draw.FocusManager
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.util.JsGlobal
import io.antarescircuit.jabbah.draw.Canvas
import io.antarescircuit.jabbah.draw.InputEventContext
import io.antarescircuit.jabbah.draw.View
import io.antarescircuit.jabbah.draw.ZoomStrategy
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.Cursor
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJs
import io.antarescircuit.jabbah.draw.graphics.OffscreenCanvases
import io.antarescircuit.jabbah.base.geom.WebCanvasContext2D
import io.antarescircuit.jabbah.draw.graphics.WebCanvasElement
import io.antarescircuit.jabbah.draw.graphics.ctxDrawCanvas
import io.antarescircuit.jabbah.draw.graphics.ctxSetFillStyleColor
import io.antarescircuit.jabbah.draw.graphics.eventDoubleProp
import io.antarescircuit.jabbah.draw.graphics.webCanvasGetContext2d
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import org.w3c.dom.events.Event
import kotlin.js.unsafeCast
import kotlin.math.ceil

/**
 * Displays a [View] on a [CanvasSurface] (a `<canvas>` on the page, or an `OffscreenCanvas` in a worker)
 * and feeds the surface's input events to the view.
 */
class CanvasJs(
	private val surface: CanvasSurface,
	override val view: View<out InputEventContext>,
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	private val propertyOwner: PropertyOwner<Any> = PropertyOwnerImpl()
) : Canvas, PropertyOwner<Any> by propertyOwner {

	companion object {
		private val LOG by logger(CanvasJs::class)

		/** Device pixels repainted around partial areas, covering antialiased edges. */
		private const val AA_MARGIN = 2.0

		/** More separate areas than this are repainted at once. */
		private const val MAX_AREAS = 48

		/**
		 * How long (ms) a zoom strategy such as zoom to fit keeps following layout changes, so that it applies to the
		 * settled page layout. After that the view stays where it is when the canvas resizes or moves.
		 */
		private const val SETTLE_MS = 500.0
	}

	private val element: WebCanvasElement = surface.canvas

	private val ctx = webCanvasGetContext2d(element)

	private val g = Graphics2DJs(ctx, ::repaint)

	private var initializing: Boolean = true

	private var disposed = false

	/** Whether a mouse button pressed on the canvas is down: moves are drags then. */
	private var pressed = false

	private val mouseListeners: MutableList<MouseEventBridge> by lazy { mutableListOf() }
	private val mouseMotionListeners: MutableList<MouseMotionEventBridge> by lazy { mutableListOf() }
	private val mouseWheelListeners: MutableList<MouseWheelEventBridge> by lazy { mutableListOf() }
	private val keyListeners: MutableList<KeyEventBridge> by lazy { mutableListOf() }

	/** ---- [Canvas] interface */

	override val devicePixelRatio: Double get() = surface.devicePixelRatio

	override val dimension: Dimension2D get() = Dimension2D(element.width, element.height)

	override var backgroundColor: Color = styleProvider.getStyle(StyleType.BACKGROUND).color.backgroundColor

	/** The last known mouse location in canvas (device pixel) coordinates. */
	override var mouseLocation: Point2D = Point2D(-1, -1)
		private set

	override val initialLayout: Boolean get() = true

	override val hasFocus: Boolean get() = surface.hasFocus

	/** Accepts drag and drop onto the canvas, e.g. of palette items. */
	var dragTargetHandler: DragTargetHandler? = null

	private var lastDevicePixelRatio = surface.devicePixelRatio

	private val resizeHandler: () -> Unit = { handleResize() }

	private val events = surface.events

    private val dragListener: (Event) -> Unit = { event -> JsGlobal.guard {
        dragTargetHandler?.let { handler ->
            val e = event.unsafeCast<WebDragEvent>()
            when (event.type) {
                "dragenter" -> handler.onDragEnter(e, eventToCanvas(e))
                "dragover" -> handler.onDragOver(e, eventToCanvas(e))
                "drop" -> handler.onDrop(e, eventToCanvas(e))
                "dragleave" -> handler.onDragLeave(e)
            }
        }
    } }

	/** The insets applied to the view's space, in device pixels (declared before `init`, which applies them first). */
	private var appliedTopInset = 0
	private var appliedLeftInset = 0

	private var pageLeft = surface.pageLeft
	private var pageTop = surface.pageTop

	/** When a zoom strategy last changed the view, see [SETTLE_MS]. */
	private var strategyAppliedAt = JsGlobal.performanceNow()

	private val strategyListener = view.addPropertyChangeListener { e ->
		if ((e.name == View.PROP_TRANSFORMATION || e.name == View.PROP_ZOOM_STRATEGY) && view.zoomStrategy != ZoomStrategy.NONE) {
			strategyAppliedAt = JsGlobal.performanceNow()
		}
	}

	/** Fractions of device pixels from [panBy] not panned yet, so that slow trackpad scrolling adds up. */
	private var panRemainderX = 0.0
	private var panRemainderY = 0.0

	init {
		propertyOwner.source = this
		view.canvas = this
		view.initialize()
		initializing = false

		surface.onResize = resizeHandler
		applyInsets()
		resize()

		// Guarded like all browser callbacks: an error here must not stop the engine (see JsGlobal.guard)
		events.addEventListener("mousedown", { JsGlobal.guard {
			pressed = true
			FocusManager.focusVisible = false
		} })
		events.addEventListener("keydown", { JsGlobal.guard {
			if (!FocusManager.focusVisible) {
				FocusManager.focusVisible = true
				repaint()
			}
		} })
		events.addEventListener("mouseup", { JsGlobal.guard { pressed = false } })
		events.addEventListener("mousemove", { e -> JsGlobal.guard { mouseLocation = eventToCanvas(e.unsafeCast<WebMouseEvent>()) } })
		events.addEventListener("mouseleave", { JsGlobal.guard { mouseLocation = Point2D(-1, -1) } })
		listOf("dragenter", "dragover", "drop", "dragleave").forEach { events.addEventListener(it, dragListener) }
		events.addEventListener("antares-zoom", { e ->
			JsGlobal.guard { zoomAt(eventDoubleProp(e, "factor"), eventDoubleProp(e, "offsetX"), eventDoubleProp(e, "offsetY")) }
		})
		events.addEventListener("antares-pan", { e -> JsGlobal.guard { panBy(eventDoubleProp(e, "dx"), eventDoubleProp(e, "dy")) } })
	}

	/** Stops drawing. Call when the canvas is discarded. */
	fun dispose() {
		disposed = true
		view.removePropertyChangeListener(strategyListener)
		if (surface.onResize === resizeHandler) surface.onResize = null
	}

	private fun handleResize() {
		// Like in Figma, panels that open or close never move the circuit: once the layout has settled, a zoom
		// strategy (e.g. zoom to fit) isn't applied again, and the view follows the canvas when it moves on the page
		if (view.zoomStrategy != ZoomStrategy.NONE && JsGlobal.performanceNow() - strategyAppliedAt > SETTLE_MS) {
			view.zoomStrategy = ZoomStrategy.NONE
		}
		applyInsets()
		resize()
		val movedX = surface.pageLeft - pageLeft
		val movedY = surface.pageTop - pageTop
		pageLeft = surface.pageLeft
		pageTop = surface.pageTop
		if (view.zoomStrategy == ZoomStrategy.NONE && (movedX != 0.0 || movedY != 0.0)) panBy(-movedX, -movedY, userPan = false)
		val dpr = surface.devicePixelRatio
		if (dpr != lastDevicePixelRatio) {
			val old = lastDevicePixelRatio
			lastDevicePixelRatio = dpr
			propertyOwner.fire(Canvas.PROP_DEVICE_PIXEL_RATIO, old, dpr)
		}
	}

	/** Excludes the parts covered by page controls from the view's space, so zooming to fit keeps content visible. */
	private fun applyInsets() {
		val dpr = surface.devicePixelRatio
		val top = ceil(surface.topInset * dpr).toInt().coerceAtLeast(0)
		val left = ceil(surface.leftInset * dpr).toInt().coerceAtLeast(0)
		if (top != appliedTopInset) {
			if (appliedTopInset > 0) view.space.removeTopReduction(appliedTopInset)
			if (top > 0) view.space.reduceTop(top)
			appliedTopInset = top
		}
		if (left != appliedLeftInset) {
			if (appliedLeftInset > 0) view.space.removeLeftReduction(appliedLeftInset)
			if (left > 0) view.space.reduceLeft(left)
			appliedLeftInset = left
		}
	}

	private fun resize() {
		val oldDimension = dimension
		val dpr = surface.devicePixelRatio
		val width = ceil(surface.cssWidth * dpr).toInt()
		val height = ceil(surface.cssHeight * dpr).toInt()
		if (width == oldDimension.width.toInt() && height == oldDimension.height.toInt()) return
		LOG.debug("Resize CanvasJs w=$width, h=$height")
		element.width = width
		element.height = height
		repaint()
		propertyOwner.fire(Canvas.PROP_DIMENSION, oldDimension, dimension)
	}

	/** Zooms by [factor] around a point in CSS pixels, like a pinch gesture. The navigator keeps the zoom limits. */
	fun zoomAt(factor: Double, x: Double, y: Double) {
		// Before zooming, so that the change counts as the user's (see GraphFrame)
		view.zoomStrategy = ZoomStrategy.NONE
		val dpr = surface.devicePixelRatio
		view.navigator.multiplyZoomFactor(factor, Point2D(x * dpr, y * dpr))
	}

	/**
	 * Pans by CSS pixels, like scrolling. The previous frame is scrolled, so only the uncovered strips get painted.
	 * Fractions of device pixels are kept for the next pan, so many small trackpad deltas add up exactly.
	 */
	fun panBy(dx: Double, dy: Double) = panBy(dx, dy, userPan = true)

	private fun panBy(dx: Double, dy: Double, userPan: Boolean) {
		val dpr = surface.devicePixelRatio
		panRemainderX += dx * dpr
		panRemainderY += dy * dpr
		val x = panRemainderX.toInt()
		val y = panRemainderY.toInt()
		panRemainderX -= x
		panRemainderY -= y
		if (x == 0 && y == 0) return
		if (userPan) view.zoomStrategy = ZoomStrategy.NONE
		panning = true
		try {
			view.navigator.panBy(x, y)
		} finally {
			panning = false
		}
		scrollX += x
		scrollY += y
		// Areas waiting to be repainted move with the scrolled pixels
		dirty.forEach { it.moveBy(Point2D(x, y)) }
		scheduleFrame()
	}

	override fun requestViewFocus() {
		surface.focus()
	}

	override fun setCursor(cursor: Cursor) {
		surface.setCursor(
			when (cursor) {
				Cursor.DEFAULT -> "default"
				Cursor.WAIT -> "wait"
				Cursor.CLICK -> "pointer"
				Cursor.MOVE -> "move"
				Cursor.CROSSHAIR -> "crosshair"
				Cursor.NW_RESIZE -> "nw-resize"
				Cursor.N_RESIZE -> "n-resize"
				Cursor.NE_RESIZE -> "ne-resize"
				Cursor.E_RESIZE -> "e-resize"
				Cursor.SE_RESIZE -> "se-resize"
				Cursor.S_RESIZE -> "s-resize"
				Cursor.SW_RESIZE -> "sw-resize"
				Cursor.W_RESIZE -> "w-resize"
				Cursor.TEXT -> "text"
			}
		)
	}

	/** ---- Painting: each frame repaints the union of the dirty areas, scrolls after pans, or repaints all. */

	/** Set while [panBy] moves the view: the full repaint that the view requests then is replaced by scrolling. */
	private var panning = false
	private var fullRepaint = true
	private var scrollX = 0
	private var scrollY = 0
	/** The areas to repaint in device pixels, merged where they overlap. */
	private val dirty = mutableListOf<Rectangle2D>()
	private var frameRequested = false
	private val stats = RenderStats()

	override fun repaint() {
		if (!panning) fullRepaint = true
		scheduleFrame()
	}

	override fun repaint(x: Int, y: Int, width: Int, height: Int) {
		if (width <= 0 || height <= 0) return
		val w = element.width
		val h = element.height
		if (x <= 0 && y <= 0 && x + width >= w && y + height >= h) {
			repaint()
			return
		}
		var area = Rectangle2D(x.toDouble(), y.toDouble(), width.toDouble(), height.toDouble())
		var i = 0
		while (i < dirty.size) {
			if (dirty[i].intersects(area)) {
				area = area.add(dirty.removeAt(i)) as Rectangle2D
				i = 0
			} else {
				i++
			}
		}
		dirty.add(area)
		scheduleFrame()
	}

	private fun scheduleFrame() {
		if (frameRequested || disposed) return
		frameRequested = true
		JsGlobal.requestAnimationFrame {
			frameRequested = false
			if (!disposed) paintFrame()
		}
	}

	private fun paintFrame() {
		val w = element.width.toDouble()
		val h = element.height.toDouble()
		if (w <= 0 || h <= 0 || initializing) return
		val start = JsGlobal.performanceNow()
		val dx = scrollX
		val dy = scrollY
		val areas = dirty.toList()
		val full = fullRepaint || (dx != 0 || dy != 0) && (kotlin.math.abs(dx) >= w || kotlin.math.abs(dy) >= h) ||
			areas.sumOf { it.width * it.height } > 0.5 * w * h || areas.size > MAX_AREAS
		fullRepaint = false
		scrollX = 0
		scrollY = 0
		dirty.clear()
		g.resetAppliedState()
		val kind = when {
			full -> {
				paintArea(0.0, 0.0, w, h, clipped = false)
				RenderStats.Kind.FULL
			}
			dx != 0 || dy != 0 -> {
				scroll(dx, dy, w, h)
				areas.forEach { paintArea(it.x, it.y, it.width, it.height, clipped = true) }
				RenderStats.Kind.SCROLL
			}
			areas.isNotEmpty() -> {
				areas.forEach { paintArea(it.x, it.y, it.width, it.height, clipped = true) }
				RenderStats.Kind.PARTIAL
			}
			else -> return
		}
		stats.record(kind, JsGlobal.performanceNow() - start)
	}

	/**
	 * Holds a copy of the previous frame while scrolling. Drawing a canvas onto itself works in software rendering, but
	 * smears with GPU-backed canvases (duplicated grid lines after panning).
	 */
	private var scrollBuffer: WebCanvasElement? = null
	private var scrollBufferCtx: WebCanvasContext2D? = null

	/** Moves the previous frame by ([dx], [dy]) device pixels and paints the uncovered strips. */
	private fun scroll(dx: Int, dy: Int, w: Double, h: Double) {
		val buffer = scrollBuffer ?: OffscreenCanvases.create(element.width, element.height).also {
			scrollBuffer = it
			scrollBufferCtx = OffscreenCanvases.context2d(it)
		}
		// Setting the size clears the buffer (and resizes it after the canvas was resized)
		buffer.width = element.width
		buffer.height = element.height
		ctxDrawCanvas(scrollBufferCtx!!, element, 0.0, 0.0)
		ctx.save()
		ctx.setTransform(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
		ctxDrawCanvas(ctx, buffer, dx.toDouble(), dy.toDouble())
		ctx.restore()
		if (dx > 0) paintArea(0.0, 0.0, dx.toDouble(), h, clipped = true)
		if (dx < 0) paintArea(w + dx, 0.0, -dx.toDouble(), h, clipped = true)
		if (dy > 0) paintArea(0.0, 0.0, w, dy.toDouble(), clipped = true)
		if (dy < 0) paintArea(0.0, h + dy, w, -dy.toDouble(), clipped = true)
	}

	/**
	 * Clears and paints an area given in device pixels. Partial areas are widened to whole pixels plus a margin for
	 * antialiasing, so that the repainted pixels are computed completely and no seams remain at their border.
	 */
	private fun paintArea(x: Double, y: Double, width: Double, height: Double, clipped: Boolean) {
		val w = element.width.toDouble()
		val h = element.height.toDouble()
		val x1 = kotlin.math.max(0.0, kotlin.math.floor(x) - AA_MARGIN)
		val y1 = kotlin.math.max(0.0, kotlin.math.floor(y) - AA_MARGIN)
		val x2 = kotlin.math.min(w, kotlin.math.ceil(x + width) + AA_MARGIN)
		val y2 = kotlin.math.min(h, kotlin.math.ceil(y + height) + AA_MARGIN)
		if (x2 <= x1 || y2 <= y1) return

		ctx.save()
		ctx.setTransform(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
		if (clipped) {
			ctx.beginPath()
			ctx.rect(x1, y1, x2 - x1, y2 - y1)
			ctx.clip()
		}
		ctxSetFillStyleColor(ctx, Graphics2DJs.cachedJsColor(backgroundColor))
		ctx.fillRect(x1, y1, x2 - x1, y2 - y1)

		g.deviceClip = if (clipped) Rectangle2D(x1, y1, x2 - x1, y2 - y1) else null
		g.resetAppliedState()
		val dpr = devicePixelRatio
		ctx.scale(dpr, dpr)
		try {
			paint()
		} finally {
			g.deviceClip = null
			ctx.restore()
		}
	}

	/** Paint counts and times, for measuring the editor's performance (see AntaresWebEditor.renderStats). */
	fun renderStats(): String = stats.toJson()

	override fun addMouseListener(l: MouseListener) {
		if (mouseListeners.any { it.listener === l }) return
		mouseListeners.add(MouseEventBridge(events, ::eventToCanvas, l, this))
	}

	override fun removeMouseListener(l: MouseListener) {
		val bridge = mouseListeners.firstOrNull { it.listener === l } ?: return
		bridge.detach()
		mouseListeners.remove(bridge)
	}

	override fun addMouseMotionListener(l: MouseMotionListener) {
		if (mouseMotionListeners.any { it.listener === l }) return
		mouseMotionListeners.add(MouseMotionEventBridge(events, ::eventToCanvas, l, this) { pressed })
	}

	override fun removeMouseMotionListener(l: MouseMotionListener) {
		val bridge = mouseMotionListeners.firstOrNull { it.listener === l } ?: return
		bridge.detach()
		mouseMotionListeners.remove(bridge)
	}

	override fun addMouseWheelListener(l: MouseWheelListener) {
		if (mouseWheelListeners.any { it.listener === l }) return
		mouseWheelListeners.add(MouseWheelEventBridge(events, ::eventToCanvas, l, this))
	}

	override fun removeMouseWheelListener(l: MouseWheelListener) {
		val bridge = mouseWheelListeners.firstOrNull { it.listener === l } ?: return
		bridge.detach()
		mouseWheelListeners.remove(bridge)
	}

	override fun addKeyListener(l: KeyListener) {
		if (keyListeners.any { it.listener === l }) return
		keyListeners.add(KeyEventBridge(events, l, this))
	}

	override fun removeKeyListener(l: KeyListener) {
		val bridge = keyListeners.firstOrNull { it.listener === l } ?: return
		bridge.detach()
		keyListeners.remove(bridge)
	}

	override fun setToolTipText(text: String?) { }

	/** Delivers a synthetic event, e.g. a click or key press played back by a use case, to the listeners. */
	override fun dispatchEvent(e: InputEvent) {
		when {
			e is MouseEvent && e.type == MouseEventType.PRESSED -> mouseListeners.toList().forEach { it.listener.mousePressed(e) }
			e is MouseEvent && e.type == MouseEventType.RELEASED -> mouseListeners.toList().forEach { it.listener.mouseReleased(e) }
			e is MouseEvent && e.type == MouseEventType.MOVED -> mouseMotionListeners.toList().forEach { it.listener.mouseMoved(e) }
			// Auto-panning repeats the last drag after it moved the view, so that the dragged parts follow
			e is MouseEvent && e.type == MouseEventType.DRAGGED -> mouseMotionListeners.toList().forEach { it.listener.mouseDragged(e) }
			e is KeyEvent && e.type == KeyEventType.PRESSED -> keyListeners.toList().forEach { it.listener.keyPressed(e) }
			e is KeyEvent && e.type == KeyEventType.RELEASED -> keyListeners.toList().forEach { it.listener.keyReleased(e) }
			else -> LOG.warn("dispatchEvent: ${e::class.simpleName} not supported")
		}
	}

	override fun fire(name: String, oldValue: Any?, newValue: Any?) { }

	/** ---- [CanvasJs] */

	private fun paint() {
		if (!initializing) {
			view.paint(g)
		}
	}

    /** Converts an event location in CSS pixels relative to the canvas into canvas (device pixel) coordinates. */
    private fun eventToCanvas(event: WebMouseEvent): Point2D {
        val dpr = surface.devicePixelRatio
        return Point2D((event.offsetX * dpr).toInt(), (event.offsetY * dpr).toInt())
    }
}
