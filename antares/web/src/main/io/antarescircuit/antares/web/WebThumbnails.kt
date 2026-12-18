package io.antarescircuit.antares.web

import io.antarescircuit.antares.view.DigitalComponentViewDrawer
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.drawable.DefaultDrawableDrawer
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJs
import io.antarescircuit.jabbah.draw.graphics.OffscreenCanvases
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.library.LibraryElement
import io.antarescircuit.jabbah.graph.model.GraphElement
import kotlin.math.min

/**
 * Renders small preview images of library elements for the component palette,
 * the same way the desktop's library preview draws them.
 */
internal class WebThumbnails {

	companion object {
		private val LOG by logger(WebThumbnails::class)
		private const val PADDING = 2.0
	}

	private val drawer = DigitalComponentViewDrawer(DefaultDrawableDrawer())
	private val appContext = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed()))

	/** Renders a PNG data URL of [element] fitted into [width] x [height] CSS pixels and delivers it to [onDone] ("" on failure). */
	fun render(element: LibraryElement, width: Int, height: Int, pixelRatio: Double, onDone: (String) -> Unit) {
		val component = try {
			element.getNewInstance<GraphElement>()
		} catch (t: Throwable) {
			LOG.debug("Cannot render thumbnail of ${element.name.value}: ${t.message}")
			onDone("")
			return
		}
		render(component, width, height, pixelRatio, onDone)
	}

	/** Renders a PNG data URL of [component] (e.g. a figure for symbols) like [render] does for library elements. */
	fun render(component: Component, width: Int, height: Int, pixelRatio: Double, onDone: (String) -> Unit) {
		try {
			component.location = Point2D(0, 0)
			val box = component.boundingBox
			val scale = min(
				min((width - 2 * PADDING) / box.width, (height - 2 * PADDING) / box.height),
				1.0
			)
			// A canvas per thumbnail, as encoding it finishes asynchronously
			val canvas = OffscreenCanvases.create((width * pixelRatio).toInt(), (height * pixelRatio).toInt())
			val ctx = OffscreenCanvases.context2d(canvas)
			val s = scale * pixelRatio
			val dx = (width - box.width * scale) / 2 - box.x * scale
			val dy = (height - box.height * scale) / 2 - box.y * scale
			// Graphics2DJs keeps its own transform and applies it to the context when drawing
			val g = Graphics2DJs(ctx)
			g.translate(dx * pixelRatio, dy * pixelRatio)
			g.scale(s, s)
			// Large parts are scaled down a lot: keep their outlines about a pixel wide
			g.minLineWidth = 0.9 / scale
			drawer.process(DrawModule.drawContextFactory(g, null, appContext), component)
			OffscreenCanvases.toDataUrl(canvas, "image/png", onSuccess = onDone, onError = { onDone("") })
		} catch (t: Throwable) {
			LOG.debug("Cannot render thumbnail of ${component.type}: ${t.message}")
			onDone("")
		}
	}
}
