package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.JsExportable
import io.antarescircuit.jabbah.draw.graphics.OffscreenCanvases
import kotlin.js.JsString
import kotlin.js.Promise

import io.antarescircuit.antares.view.theme.AntaresThemes
import io.antarescircuit.jabbah.base.geom.Margin
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.drawable.Page
import io.antarescircuit.jabbah.draw.drawable.PageOrientation
import io.antarescircuit.jabbah.draw.drawable.PageSize
import io.antarescircuit.jabbah.draw.drawable.Resolution
import io.antarescircuit.jabbah.draw.graphics.FontImpl
import io.antarescircuit.jabbah.draw.graphics.FontStyle
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJs
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.draw.style.DrawTheme
import io.antarescircuit.jabbah.draw.style.Theme
import io.antarescircuit.jabbah.draw.style.Themes
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.library.ContainerLibraryElement
import io.antarescircuit.jabbah.graph.poster.PosterElement
import io.antarescircuit.jabbah.graph.poster.PosterPacker

/**
 * A printable overview of the circuits of the open project (desktop: `CreatePosterAction`, `PosterViewerSwing`).
 * The circuits are packed onto one page with the desktop's [PosterPacker], all at the same zoom, and rendered
 * into a PNG image.
 */
@JsExportable
class WebPoster internal constructor(private val ctx: WebEditorContext) {

	companion object {
		private val LOG by logger(WebPoster::class)

		// The same layout as the desktop's PosterViewerController (in millimeter)
		private const val GAP = 2
		private val PAGE_MARGIN = Margin.allOf(5)
		private val ELEM_MARGIN = Margin(5, 2, 2, 2)

		/** The project's name at the top of the page, unlike the desktop, so that printed posters say what they show. */
		private val HEADER_FONT = FontImpl(style = FontStyle.BOLD.value, size = 6)
		private const val HEADER_HEIGHT = 9
	}

	private val appContext = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed()))

	/**
	 * Describes the poster options as JSON: page sizes, orientations, resolutions (dpi) and the circuits of the
	 * project (uuid, name), or `null` without project.
	 */
	fun options(): String = ctx.guarded("null") {
		val project = ctx.project ?: return@guarded "null"
		val circuits = circuitsOf().map { element ->
			val uuid = element.uuid.id
			val name = element.name.value
			jObj {
				"uuid" to uuid
				"name" to name
			}
		}
		val sizes = PageSize.PREDEFINED.map { it.customName }
		val orientations = PageOrientation.entries.map { orientation ->
			val id = orientation.customName
			val label = orientation.toString()
			jObj {
				"id" to id
				"label" to label
			}
		}
		val resolutions = Resolution.PREDEFINED.map { it.dpi }
		val projectName = project.name.value
		toJson(jObj {
			"project" to projectName
			"circuits" to jArr(circuits)
			"sizes" to jArrStr(sizes)
			"orientations" to jArr(orientations)
			"resolutions" to jArrInt(resolutions)
		})
	}

	/**
	 * Renders the circuits with the given [uuids] onto a page of [size] (e.g. "A4") and [orientation]
	 * ("portrait" or "landscape") with [pixelsPerMm] and returns a PNG data URL, or `null` on failure.
	 * Posters are meant for printing, so they always use the light theme.
	 */
	fun render(uuids: Array<String>, size: String, orientation: String, borders: Boolean, pixelsPerMm: Double): Promise<JsString>? =
		if (ctx.project == null) null else webStringPromise { resolve, reject ->
			renderAsync(uuids, size, orientation, borders, pixelsPerMm) { url ->
				if (url != null) resolve(url) else reject("Cannot render poster")
			}
		}

	internal fun renderAsync(
		uuids: Array<String>,
		size: String,
		orientation: String,
		borders: Boolean,
		pixelsPerMm: Double,
		onDone: (String?) -> Unit,
	) {
		var handedOff = false
		ctx.guarded(Unit) {
			val project = ctx.project ?: return@guarded
			val margin = PAGE_MARGIN.let { Margin(it.top + HEADER_HEIGHT, it.left, it.bottom, it.right) }
			val page = Page(PageSize.predefinedWithName(size), PageOrientation.withName(orientation), margin)
			val header = Label(displayName(project.name.value), HEADER_FONT, horizontalAlignment = HorizontalAlignment.LEFT, verticalAlignment = VerticalAlignment.TOP, richText = false)
			val selected = uuids.toSet()
			val elements = circuitsOf().filter { it.uuid.id in selected }.map {
				PosterElement(project.libraryService.getMetaGraph(project, it), drawBorder = borders, margin = ELEM_MARGIN)
			}
			if (elements.isNotEmpty()) PosterPacker(page, elements, GAP).pack()

			val theme = Themes.get<Theme>()
			if (theme.dark) AntaresThemes.install(AntaresWebEditor.LIGHT_THEME)
			try {
				draw(page, header, elements, pixelsPerMm, onDone)
				handedOff = true
			} finally {
				if (theme.dark) AntaresThemes.install(theme.name)
			}
		}
		if (!handedOff) onDone(null)
	}

	private fun draw(page: Page, header: Label, elements: List<PosterElement>, pixelsPerMm: Double, onDone: (String?) -> Unit) {
		val canvas = OffscreenCanvases.create((page.width * pixelsPerMm).toInt(), (page.height * pixelsPerMm).toInt())
		val g = Graphics2DJs(OffscreenCanvases.context2d(canvas))
		g.color = Themes.get<DrawTheme>().background.color.backgroundColor
		g.fillRect(0.0, 0.0, canvas.width.toDouble(), canvas.height.toDouble())
		g.scale(pixelsPerMm, pixelsPerMm)
		val context = DrawModule.drawContextFactory(g, null, appContext)
		g.color = Themes.get<DrawTheme>().text.color.foregroundColor
		g.translate(PAGE_MARGIN.left.toDouble(), PAGE_MARGIN.top.toDouble())
		header.draw(context)
		g.translate(-PAGE_MARGIN.left.toDouble(), -PAGE_MARGIN.top.toDouble())
		elements.forEach { element ->
			try {
				element.draw(context)
			} catch (t: Throwable) {
				LOG.error("Cannot draw ${element.metaGraph.name} on the poster: ${t.message}")
			}
		}
		OffscreenCanvases.toDataUrl(canvas, "image/png", onSuccess = { onDone(it) }, onError = { onDone(null) })
	}

	private fun circuitsOf(): List<ContainerLibraryElement> =
		ctx.project?.allLocalItems { it is ContainerLibraryElement }?.map { it as ContainerLibraryElement }.orEmpty()
}
