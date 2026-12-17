package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.JsExportable
import io.antarescircuit.jabbah.draw.graphics.OffscreenCanvases
import kotlin.js.JsString
import kotlin.js.Promise

import io.antarescircuit.antares.model.oscilloscope.DigitalTrace
import io.antarescircuit.antares.model.oscilloscope.VcdExport
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.view.DigitalGraphView
import io.antarescircuit.antares.view.theme.AntaresThemes
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.richtext.RichText
import io.antarescircuit.jabbah.draw.DrawableContainer
import io.antarescircuit.jabbah.draw.MainContent
import io.antarescircuit.jabbah.draw.View
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJs
import io.antarescircuit.jabbah.draw.graphics.SvgGraphics2D
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.draw.style.Themes
import io.antarescircuit.jabbah.draw.view.DrawViewModule
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.MetaGraphBundleImportResultType
import io.antarescircuit.jabbah.graph.model.oscilloscope.SignalHistoriesType
import io.antarescircuit.jabbah.graph.model.oscilloscope.SignalHistoryEntry
import io.antarescircuit.jabbah.graph.model.vertice.BrokenReferenceException
import io.antarescircuit.jabbah.graph.view.oscilloscope.OscilloscopeView
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.math.ceil
import kotlin.math.min

/**
 * Exports of the open circuit: SVG and raster images (desktop: `ExportSvgAction`, `ExportRasterImageAction`),
 * oscilloscope waveforms as VCD (`ExportVcdAction`) and single circuits as bundles (`ExportMetaGraphAction`,
 * `ImportMetaGraphAction`).
 */
@JsExportable
class WebExport internal constructor(private val ctx: WebEditorContext) {

	companion object {
		/** Space around the drawing, in drawing units (desktop raster export: `RasterImageExporter.IMAGE_INSET`). */
		private const val INSET = 20.0

		/** Raster images larger than this (in pixels per side) are refused, browsers fail on huge canvases. */
		private const val MAX_IMAGE_SIZE = 16_384
	}

	/** The view shown in the editor: the circuit, the symbol or a focused side view. */
	private val view: View<*> get() = DrawViewModule.viewManager.activeView?.view ?: ctx.editor.view

	/** Returns the drawing's [MainContent], or `null` if there is nothing to export. */
	private fun content(): MainContent? =
		view.mainContent.takeIf { c ->
			val drawables = (c.drawable as? DrawableContainer<*>)?.drawables
			// Editing guides alone (a symbol's origin crosshair) aren't an image
			drawables != null && drawables.any { it.visible && it !is io.antarescircuit.jabbah.graph.container.OriginIndicator } &&
				!c.drawable.boundingBox.isEmpty
		}

	/**
	 * Draws the content with [theme] (a theme name, or empty for the current one) and returns [block]'s result.
	 * Other themes are activated only while drawing, the editor repaints later and doesn't notice the switch.
	 */
	private fun <T> withTheme(theme: String, block: (MainContent) -> T): T? {
		val current = Themes.get<io.antarescircuit.jabbah.draw.style.Theme>().name
		val switch = theme.isNotEmpty() && theme != current && Themes.exists(theme)
		if (switch) {
			Themes.store(theme)
			AntaresThemes.install()
		}
		try {
			return content()?.let { withoutGuides(it, block) }
		} finally {
			if (switch) {
				Themes.store(current)
				AntaresThemes.install()
			}
		}
	}

	/** Runs [block] with editing guides hidden, e.g. the origin crosshair of a symbol, which isn't part of the image. */
	private fun <T> withoutGuides(content: MainContent, block: (MainContent) -> T): T {
		val guides = (content.drawable as? DrawableContainer<*>)?.drawables
			?.filter { it is io.antarescircuit.jabbah.graph.container.OriginIndicator && it.visible }.orEmpty()
		guides.forEach { it.visible = false }
		try {
			return block(content)
		} finally {
			guides.forEach { it.visible = true }
		}
	}

	/** The bounds of the visible parts of [content] (hidden guides don't count). */
	private fun visibleBounds(content: MainContent): io.antarescircuit.jabbah.base.geom.RectangularShape {
		val drawables = (content.drawable as? DrawableContainer<*>)?.drawables ?: return content.drawable.boundingBox
		return drawables.filter { it.visible }.map { it.boundingBox }
			.reduceOrNull { a, b -> io.antarescircuit.jabbah.base.geom.Rectangle2D(a).add(b) } ?: content.drawable.boundingBox
	}

	/** Returns the selectable themes as JSON: `[{id, dark}]` with the current one first. */
	fun themes(): String = ctx.guarded("[]") {
		val current = Themes.get<io.antarescircuit.jabbah.draw.style.Theme>().name
		val all = mutableListOf<io.antarescircuit.jabbah.draw.style.Theme>()
		Themes.allThemes().forEach { all.add(it) }
		toJson(all.sortedBy { if (it.name == current) 0 else 1 }.map { t ->
			val id = t.name
			val dark = t.dark
			jObj {
				"id" to id
				"dark" to dark
			}
		})
	}

	/** Returns the size of the drawing (including a margin) as JSON `{width, height}`, or `null` if it is empty. */
	fun drawingSize(): String = ctx.guarded("null") {
		val box = content()?.let { c -> withoutGuides(c) { visibleBounds(it) } } ?: return@guarded "null"
		val width = ceil(box.width + 2 * INSET).toInt()
		val height = ceil(box.height + 2 * INSET).toInt()
		toJson(jObj {
			"width" to width
			"height" to height
		})
	}

	/**
	 * Returns the drawing as SVG document drawn with [theme] (empty for the current one),
	 * with the theme's background unless [transparent]. Returns an empty string if there is nothing to export.
	 */
	fun svg(theme: String, transparent: Boolean): String = ctx.guarded("") {
		withTheme(theme) { content ->
			val g = SvgGraphics2D()
			(content.drawable as DrawableContainer<*>).drawStandalone(DrawModule.drawContextFactory(g, null, view.applicationContext))
			val box = visibleBounds(content)
			g.toSvg(box.x - INSET, box.y - INSET, box.width + 2 * INSET, box.height + 2 * INSET, content.background.takeUnless { transparent })
		} ?: ""
	}

	/**
	 * Renders the drawing into a [width] x [height] pixel image of [type] (e.g. "image/png"), like the desktop's
	 * `RasterImageExporter`: scaled to fit (never enlarged beyond [maxScale]) and centered.
	 * Returns the image as `data:` URL, or an empty string if there is nothing to export.
	 */
	fun rasterImage(width: Int, height: Int, maxScale: Double, theme: String, transparent: Boolean, type: String): Promise<JsString> =
		webStringPromise { resolve, _ ->
			rasterImageAsync(width, height, maxScale, theme, transparent, type, resolve)
		}

	internal fun rasterImageAsync(
		width: Int,
		height: Int,
		maxScale: Double,
		theme: String,
		transparent: Boolean,
		type: String,
		onDone: (String) -> Unit,
	) {
		var handedOff = false
		ctx.guarded(Unit) {
			require(width in 1..MAX_IMAGE_SIZE && height in 1..MAX_IMAGE_SIZE) { "The image must be between 1 and $MAX_IMAGE_SIZE pixels wide and high" }
			withTheme(theme) { content ->
				val box = visibleBounds(content)
				val zoom = min(maxScale, min((width - 2 * INSET) / box.width, (height - 2 * INSET) / box.height))
				val dx = (width - zoom * box.width) / 2
				val dy = (height - zoom * box.height) / 2
				val canvas = OffscreenCanvases.create(width, height)
				val c2d = OffscreenCanvases.context2d(canvas)
				if (!transparent || type == "image/jpeg") {
					OffscreenCanvases.fillRect(
						c2d,
						io.antarescircuit.jabbah.draw.graphics.AbstractGraphics2D.toJsColor(content.background),
						0.0, 0.0, width.toDouble(), height.toDouble(),
					)
				}
				val g = Graphics2DJs(c2d)
				g.translate(dx, dy)
				g.scale(zoom, zoom)
				g.translate(-box.x, -box.y)
				(content.drawable as DrawableContainer<*>).drawStandalone(DrawModule.drawContextFactory(g, null, view.applicationContext))
				OffscreenCanvases.toDataUrl(canvas, type, onSuccess = onDone, onError = { onDone("") })
				handedOff = true
			}
		}
		if (!handedOff) onDone("")
	}

	/**
	 * Returns the waveforms recorded by the oscilloscope of the open digital circuit as Value Change Dump
	 * in JSON `{vcd}`, or `{error}` with a translated message if nothing has been recorded.
	 */
	fun vcd(): String = ctx.guarded("null") {
		val drawing = view.mainContent.drawable as? DigitalGraphView
			?: ctx.editor.view.mainContent.drawable as? DigitalGraphView
		val scope = (drawing?.getDrawable { it is OscilloscopeView } as? OscilloscopeView)?.model
		val traces = scope?.getPorts()?.mapNotNull { port ->
			val probeName = port.name ?: return@mapNotNull null
			val entries = scope.getSignalHistory(probeName)?.getEntriesSince(0)?.asSequence()?.mapNotNull { entry ->
				(entry.signal as? DigitalSignal)?.let { SignalHistoryEntry(it, entry.time) }
			}?.toList().orEmpty()
			if (entries.isEmpty()) null else DigitalTrace(probeName, entries)
		}.orEmpty()
		if (traces.isEmpty()) {
			val error = Translations.getString("antares.action.exportVcd.empty")
			return@guarded toJson(jObj { "error" to error })
		}
		val endTime = scope!!.maxTime
		val clocked = scope.mode == SignalHistoriesType.Clocked
		val text = buildString { VcdExport.write(traces, this, endTime, clocked) }
		toJson(jObj { "vcd" to text })
	}

	/**
	 * Returns the circuit [uuid] and all its sub-circuits that are not part of a system library as bundle file
	 * contents (the XML to be zipped, like the desktop's `ExportMetaGraphAction`) in JSON `{xml, name}`,
	 * or `{error}` if a sub-circuit is missing.
	 */
	fun circuitBundle(uuid: String): String = ctx.guarded("null") {
		ctx.saveNow()
		val element = LibraryModule.libraryHolder.getContainerLibraryElement(UUID(uuid)) ?: return@guarded "null"
		val library = element.library ?: return@guarded "null"
		try {
			val metaGraph = library.libraryService.getMetaGraph(library, element)
			val name = RichText.stripToPlainText(metaGraph.name)
			val xml = StorableCloner.serialize(LibraryModule.libraryHolder.createBundle(metaGraph))
			toJson(jObj {
				"xml" to xml
				"name" to name
			})
		} catch (_: BrokenReferenceException) {
			val error = Translations.getString("library.action.exportMetaGraph.brokenRef.msg")
			toJson(jObj { "error" to error })
		}
	}

	/**
	 * Imports a circuit bundle ([xml] unpacked from the ZIP file) into a new folder of the open project,
	 * like the desktop's `ImportMetaGraphAction`. Returns JSON `{result, message}` with result `success`,
	 * `conflict` (circuits already exist; call again with [replace] to replace them), `systemConflict`
	 * (circuits exist in a built-in library; call again with [copySystem] to import copies) or `error`.
	 */
	fun importCircuitBundle(xml: String, bundleName: String, replace: Boolean, copySystem: Boolean): String = ctx.guarded("null") {
		val project = ctx.project ?: return@guarded "null"
		ctx.saveNow()
		val result = project.libraryService.importMetaGraphBundle(
			xml, bundleName, project, replace, LibraryModule.libraryHolder, copySystem
		)
		val type = when (result.type) {
			MetaGraphBundleImportResultType.Success -> "success"
			MetaGraphBundleImportResultType.UuidAlreadyExists -> "conflict"
			MetaGraphBundleImportResultType.SystemUuidAlreadyExists -> "systemConflict"
			else -> "error"
		}
		val message = when (result.type) {
			MetaGraphBundleImportResultType.Success -> Translations.getString("library.action.importMetaGraph.success.msg")
			MetaGraphBundleImportResultType.Invalid -> Translations.getString("library.action.importMetaGraph.invalid.msg", bundleName)
			MetaGraphBundleImportResultType.StaleLibraryReference -> Translations.getString("library.action.importMetaGraph.staleLibraryReference.msg", bundleName)
			MetaGraphBundleImportResultType.UuidAlreadyExists -> Translations.getString("library.action.importMetaGraph.uuidAlreadyExists.msg")
			MetaGraphBundleImportResultType.SystemUuidAlreadyExists -> Translations.getString("library.action.importMetaGraph.systemUuidAlreadyExists.msg")
			MetaGraphBundleImportResultType.ApplicationTooOld -> result.param ?: ""
		}
		ctx.notifyChanged()
		toJson(jObj {
			"result" to type
			"message" to message
		})
	}
}
