package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.util.JsGlobal

import io.antarescircuit.antares.module.AntaresModuleJs
import io.antarescircuit.antares.view.theme.AntaresThemes
import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.jabbah.app.BeforeSaveEvent
import io.antarescircuit.jabbah.app.CurrentApplicationVersion
import io.antarescircuit.jabbah.base.Action
import io.antarescircuit.jabbah.base.DataLocation
import io.antarescircuit.jabbah.base.JsExportable
import io.antarescircuit.jabbah.base.Language
import io.antarescircuit.jabbah.base.LogLevel
import io.antarescircuit.jabbah.base.LogSystem
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.base.module.BaseModuleJs
import io.antarescircuit.jabbah.base.richtext.RichText
import io.antarescircuit.jabbah.base.ui.Clipboard
import io.antarescircuit.jabbah.draw.ZoomStrategy
import io.antarescircuit.jabbah.draw.style.Themes
import io.antarescircuit.jabbah.draw.view.CanvasJs
import io.antarescircuit.jabbah.draw.view.DrawViewModule
import io.antarescircuit.jabbah.edit.Command
import io.antarescircuit.jabbah.edit.CommandEvent
import io.antarescircuit.jabbah.edit.CommandEventType
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.SnapResult
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Name
import io.antarescircuit.jabbah.edit.app.*
import io.antarescircuit.jabbah.edit.auth.DesktopUser
import io.antarescircuit.jabbah.edit.auth.DesktopUserHolder
import io.antarescircuit.jabbah.edit.auth.EditAuthModule
import io.antarescircuit.jabbah.edit.auth.UserIdentity
import io.antarescircuit.jabbah.edit.module.EditModule
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import io.antarescircuit.jabbah.graph.library.*
import io.antarescircuit.jabbah.graph.library.dictionary.LibraryDictionaryService
import io.antarescircuit.jabbah.graph.model.GraphType
import io.antarescircuit.jabbah.graph.project.Project
import io.antarescircuit.jabbah.graph.project.ProjectModule
import io.antarescircuit.jabbah.graph.ui.GraphDataViewController
import io.antarescircuit.jabbah.graph.ui.GraphFrameController
import io.antarescircuit.jabbah.graph.ui.NavigationStackEntry
import io.antarescircuit.jabbah.graph.ui.library.OpenContainerLibraryElementAction
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.graph.GraphViewCopyPasteService
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StorableCloner
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.draw.view.CanvasSurface
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.Promise

/**
 * The bridge between the Antares editor core and the web editor UI.
 *
 * Builds the same controller structure as the desktop application (data, frame, panel and edit controllers)
 * with browser views, and exposes a small API to the web application. Structured results are returned as JSON.
 * The web application is notified about changes through [onChange] and re-reads [state] etc. as needed.
 *
 * @param store synchronous file storage for system libraries (`system/...`) and user projects (`projects/...`)
 * @param dataUrl base URL of static data such as translations
 * @param onChange called (debounced) whenever the editor state might have changed
 * @param onMessage called for messages to be shown to the user: (type, title, text)
 * @param onConfirm asks the user a yes/no question and calls `answer` with the result
 */
@JsExportable
class AntaresWebEditor(
	private val store: WebFileStore,
	private val dataUrl: String,
	private val onChange: () -> Unit,
	private val onMessage: (type: String, title: String, text: String) -> Unit,
	onConfirm: (question: String, answer: (Boolean) -> Unit) -> Unit,
) {
	init {
		WebPrompts.confirm = { question, answer ->
			onConfirm(question) { yes ->
				guarded(Unit) { answer(yes) }
				notifyChanged()
			}
		}
	}

	companion object {
		/** The largest zoom (100% = 1) and the margin around the selection (CSS pixels) of [zoomToSelection]. */
		private const val MAX_SELECTION_ZOOM = 4.0
		private const val SELECTION_ZOOM_MARGIN = 40.0

		/** Ids of symbol pins added on request start here (see [addMissingSymbolPins]). */
		private const val STABLE_PORT_ID_BASE = 1_000_000

		private val LOG by logger(AntaresWebEditor::class)


		/** Command events that change the open document. */
		private val DOCUMENT_CHANGES = setOf(CommandEventType.COMMIT_TRANSACTION, CommandEventType.UNDO, CommandEventType.REDO)

		/** The local user owning all projects created in the browser. */
		private val LOCAL_USER = UserIdentity.ANYBODY

		private const val MIN_NOTIFY_INTERVAL = 100.0

		/**
		 * The lowest speed offered. Animations slow down with the speed and stop at 0, which would freeze the simulation
		 * while it shows "Running".
		 */
		const val MIN_SPEED = 10

		/** How long a single step may run without reaching a clock edge or breakpoint before it pauses anyway. */
		private const val MAX_STEP_MILLIS = 2_000.0

		/** The most clock cycles one step runs through. */
		private const val MAX_STEP_CYCLES = 1_000_000

		/** How far (in steps of two grid units) click-to-add looks for a free place. */
		private const val MAX_PLACEMENT_RINGS = 24

		const val LIGHT_THEME = "Winter"
		const val DARK_THEME = "Darcula"
	}

	private lateinit var dataController: GraphDataViewController
	private lateinit var frame: io.antarescircuit.antares.view.AntaresFrameController
	private lateinit var editView: WebGraphEditView
	private lateinit var library: WebLibrary
	private lateinit var properties: WebProperties
	private val actions = mutableMapOf<String, Action>()

	/** The document shown instead of the circuit editor, e.g. a truth table; `null` while editing a circuit. */
	var document: WebDocumentItem? = null
		private set

	/** An additional document shown in a dialog, e.g. memory contents or the documentation of a sub-circuit. */
	var dialog: WebDocumentItem? = null
		private set

	private fun showMainItem(item: io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopViewItem?) {
		document = item as? WebDocumentItem
		if (document != null && mainCanvas != null) {
			editor.active = false
			DrawViewModule.viewManager.activeView = null
		}
		notifyChanged()
	}

	private fun showChildItem(item: io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopViewItem?) {
		dialog = item as? WebDocumentItem
		notifyChanged()
	}

	/** Sub-circuits opened in their own views next to the circuit. */
	private val sideViews = mutableListOf<WebSideView>()
	private val sideCanvases = mutableMapOf<Int, CanvasJs>()

	private fun updateSideViews(shown: io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopViewItem?, closed: io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopViewItem?) {
		when {
			shown is WebSideView -> sideViews.add(shown)
			closed is WebSideView -> sideViews.remove(closed)
			shown == null && closed == null -> sideViews.clear()
		}
		val open = sideViews.map { it.id }.toSet()
		sideCanvases.filterKeys { it !in open }.forEach { (id, canvas) ->
			canvas.dispose()
			sideCanvases.remove(id)
		}
		notifyChanged()
	}

	/** Binds the canvas of side view [id] (see `state().sideViews`). */
	fun bindSideCanvas(id: Int, surface: CanvasSurface) = guarded(Unit) {
		val view = sideViews.firstOrNull { it.id == id } ?: return@guarded
		if (sideCanvases.containsKey(id)) return@guarded
		sideCanvases[id] = CanvasJs(surface, view.drawingView)
		surface.events.addEventListener("mousedown", { DrawViewModule.viewManager.activeView = view })
	}

	/** Closes side view [id], like the close button of a desktop item. */
	fun closeSideView(id: Int) = guarded(Unit) {
		val view = sideViews.firstOrNull { it.id == id } ?: return@guarded
		if (DrawViewModule.viewManager.activeView === view) DrawViewModule.viewManager.activeView = editView
		BaseModule.eventBus.post(view.createCloseRequest())
	}

	/** Opens the selected sub-circuit in its own view next to the circuit. */
	fun openInSideView() = guarded(Unit) {
		val selected = editor.view.selectionManager.selection.singleOrNull() as? io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView<*>
			?: return@guarded
		BaseModule.eventBus.post(io.antarescircuit.jabbah.graph.view.vertice.OpenSubGraphRequest(selected, newView = true, quickMode = false))
	}

	/** Closes the document shown in a dialog. */
	fun closeDialog() {
		dialog = null
		notifyChanged()
	}

	/** The open library item, if it isn't a circuit. */
	private val openLibraryItem: LibraryItem?
		get() = (dataController.data?.savable as? AbstractLibraryItemSavable)?.item?.takeIf { it !is ContainerLibraryElement }

	private var mainCanvas: CanvasJs? = null
	private var containerCanvas: CanvasJs? = null

	private var notifyScheduled = false
	private var autosaveTimer: Int? = null
	private var saving = false

	/**
	 * Whether a command changed the open document since it was last saved. The command history alone can't tell:
	 * undoing back to the opened state leaves nothing to undo, but differs from what autosave stored.
	 */
	private var unsaved = false

	/** Counts changes of documents (commands, undo, redo), so the web application can tell results of older versions. */
	private var revision = 0

	private val editor get() = frame.editor
	private val modeHolder get() = frame.applicationModeHolder
	private val scheduler get() = frame.applicationContextHolder.scheduler
	private val navigationStack get() = frame.graphPanelViewController.editViewController.graphNavigationViewController.navigationStackViewController.navigationStack

	private var lastNotify = 0.0

	/**
	 * Schedules a single change notification to the web application for all changes within one task,
	 * while simulating at most every [MIN_NOTIFY_INTERVAL] ms, because simulations post events continuously.
	 */
	private fun notifyChanged() {
		if (!notifyScheduled) {
			notifyScheduled = true
			val simulating = ::frame.isInitialized && modeHolder.currentMode.isExecute()
			val delay = if (simulating) (lastNotify + MIN_NOTIFY_INTERVAL - JsGlobal.dateNow()).coerceAtLeast(0.0) else 0.0
			JsGlobal.setTimeout({
				notifyScheduled = false
				lastNotify = JsGlobal.dateNow()
				onChange()
			}, delay.toInt())
		}
	}

	/**
	 * Initializes all modules and controllers. Translations are loaded from [dataUrl] first.
	 * The returned [Promise] resolves when the editor is ready to open a project.
	 */
	fun start(dark: Boolean, settingsJson: String): Promise<JsAny?> = webUnitPromise { resolve, reject ->
		startAsync(dark, settingsJson, resolve, reject)
	}

	/**
	 * [settingsJson]: `{"language": "de", "preferences": {key: value}}` with the user's language and display
	 * preferences (see [WebDisplayPreferences]); both are optional.
	 */
	internal fun startAsync(dark: Boolean, settingsJson: String, onDone: () -> Unit, onError: (String) -> Unit) {
		try {
			val settings = parseJson(settingsJson).jsonObject
			settings["language"]?.jsonPrimitive?.contentOrNull?.let { code ->
				if (Language.supports(code)) System.language = Language.withCode(code)
			}
			val preferences = settings["preferences"] as? JsonObject ?: JsonObject(emptyMap())
			BaseModule.eventBus = NotifyingEventBus(EventBusImpl()) { event -> handleEvent(event) }
			// Errors in timers and canvas events, e.g. of the running simulation, must not end the worker
			JsGlobal.uncaughtErrorHandler = ::failSimulation
			BaseModuleJs.translationService = StaticTranslationServiceJs(dataUrl)
			BaseModuleJs.require()
			BaseModule.properties.set(DataLocation.PROP_SERVER_URL, dataUrl)

			// Like Swing's invokeLater, run deferred work after the current event has been processed
			System.invoker = { runnable ->
				JsGlobal.setTimeout({
					try {
						runnable()
					} catch (t: Throwable) {
						failSimulation(t)
					}
				}, 0)
			}

			// Later bundles override keys of earlier ones (e.g. "antares" refines "jabbah-graph"), so they are
			// fetched in parallel but applied in this order
			val bundles = listOf("jabbah-base", "jabbah-draw", "jabbah-edit", "jabbah-execution", "jabbah-app", "jabbah-graph", "antares")
			val service = BaseModuleJs.translationService
			bundles.forEach { service.load(it) {} }
			fun loadNext(index: Int) {
				if (index >= bundles.size) {
					try {
						initialize(dark, preferences)
						onDone()
					} catch (t: Throwable) {
						onError(t.message ?: t.toString())
					}
					return
				}
				Translations.loadBundle(bundles[index]) { loadNext(index + 1) }
			}
			loadNext(0)
		} catch (t: Throwable) {
			onError(t.message ?: t.toString())
		}
	}

	private fun initialize(dark: Boolean, preferences: JsonObject) {
		EditAuthModule.require()
		EditAuthModule.userHolder = DesktopUserHolder(DesktopUser(LOCAL_USER, "", false))

		// Must be set before the view modules create the services that capture it
		EditModule.copyPasteService = GraphViewCopyPasteService()
		// A failed start shows a toast and the design errors under Issues, not also a bubble on the canvas
		io.antarescircuit.jabbah.edit.view.ComponentMessageDisplayer.hiddenMessageKeys = setOf("graph.designError.msg")

		AntaresModuleJs.persistence = WebPersistence(store)
		AntaresModuleJs.require()
		WebDisplayPreferences.apply(preferences)

		// Defaults that the desktop's UI modules define
		BaseModule.properties.set(GraphFrameController.PROP_AUTO_SWITCH, false)
		// Entering and leaving sub-circuits is instant; the page adds a short transition (see CanvasArea)
		io.antarescircuit.jabbah.edit.model.ShapeDefaults.fillOpenShapes = false
		BaseModule.properties.set(io.antarescircuit.jabbah.graph.ui.GraphNavigationViewController.PROP_DIVE_ANIMATION, false)
		BaseModule.properties.set(io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopView.PROP_DOCKING, false)
		BaseModule.properties.set(io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopView.PROP_ROWS_PER_COLUMN, 2)
		// Unlike the desktop, report drivers that conflict on a net (e.g. two enabled tri-state buffers) as an issue
		BaseModule.properties.set(
			io.antarescircuit.jabbah.graph.model.net.SignalConflictBehaviour.PROP_SIGNAL_CONFLICT_BEHAVIOUR,
			io.antarescircuit.jabbah.graph.model.net.SignalConflictBehaviour.ISSUE_WARNING.customName
		)
		BaseModule.properties.set(
			io.antarescircuit.jabbah.graph.container.ContainerDrawingLayouter.PROP_CONTAINER_DRAWING_LAYOUTER,
			io.antarescircuit.jabbah.graph.container.ContainerDrawingLayouter.Narrow.customName
		)

		CurrentApplicationVersion.codeVersion = AntaresModuleJs.CODE_VERSION
		CurrentApplicationVersion.dataVersion = AntaresModuleJs.DATA_VERSION
		LogSystem.level = LogLevel.Info

		// Higher-contrast light theme colors for the web canvas (keeps the desktop themes and dark theme untouched)
		val selFg = io.antarescircuit.jabbah.draw.graphics.Color(194, 65, 12)
		val selBg = io.antarescircuit.jabbah.draw.graphics.Color(255, 237, 213)
		val selText = io.antarescircuit.jabbah.draw.graphics.Color(154, 52, 18)
		io.antarescircuit.antares.view.theme.AbstractAntaresLightThemeBuilder.selectionStyle = io.antarescircuit.jabbah.draw.style.BasicStyle(
			color = io.antarescircuit.jabbah.draw.graphics.CompositeColor(selFg, selBg, selText)
		)
		io.antarescircuit.antares.view.theme.WinterThemeBuilder.objectColor = io.antarescircuit.jabbah.draw.graphics.CompositeColor(
			foregroundColor = io.antarescircuit.jabbah.draw.graphics.Color(30, 58, 95),
			backgroundColor = io.antarescircuit.jabbah.draw.graphics.Color(235, 242, 249),
			textColor = io.antarescircuit.jabbah.draw.graphics.Color(20, 38, 66)
		)
		io.antarescircuit.antares.view.theme.AbstractAntaresLightThemeBuilder.lightOverlay =
			io.antarescircuit.jabbah.draw.graphics.Color(255, 255, 255, 110)
		io.antarescircuit.antares.view.theme.AbstractAntaresLightThemeBuilder.lightReferenceColors = listOf(
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(161, 98, 7),
					io.antarescircuit.jabbah.draw.graphics.Color(254, 243, 199),
					io.antarescircuit.jabbah.draw.graphics.Color(113, 63, 18)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.YELLOW_ON_DARK
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(185, 28, 28),
					io.antarescircuit.jabbah.draw.graphics.Color(254, 226, 226),
					io.antarescircuit.jabbah.draw.graphics.Color(127, 29, 29)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.RED_ON_DARK
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(3, 105, 161),
					io.antarescircuit.jabbah.draw.graphics.Color(224, 242, 254),
					io.antarescircuit.jabbah.draw.graphics.Color(12, 74, 110)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.BLUE_ON_DARK
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(21, 128, 61),
					io.antarescircuit.jabbah.draw.graphics.Color(220, 252, 231),
					io.antarescircuit.jabbah.draw.graphics.Color(20, 83, 45)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.GREEN_ON_DARK
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(190, 24, 93),
					io.antarescircuit.jabbah.draw.graphics.Color(252, 231, 243),
					io.antarescircuit.jabbah.draw.graphics.Color(131, 24, 67)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.PINK_ON_DARK
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(109, 40, 217),
					io.antarescircuit.jabbah.draw.graphics.Color(237, 233, 254),
					io.antarescircuit.jabbah.draw.graphics.Color(76, 29, 149)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.VIOLET_ON_DARK
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.CompositeColor(
					io.antarescircuit.jabbah.draw.graphics.Color(71, 85, 105),
					io.antarescircuit.jabbah.draw.graphics.Color(226, 232, 240),
					io.antarescircuit.jabbah.draw.graphics.Color(30, 41, 59)
				),
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.GRAY.darker()
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.WHITE,
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.WHITE.darker()
			),
			io.antarescircuit.jabbah.draw.graphics.ReferenceColor(
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.BLACK,
				io.antarescircuit.jabbah.draw.graphics.DrawGraphicsModule.BLACK.darker()
			)
		)
		// Yellow wires on white need a darker yellow
		io.antarescircuit.antares.view.theme.AbstractAntaresLightThemeBuilder.lightPredefinedColors =
			io.antarescircuit.jabbah.draw.style.DrawTheme.DEF_PREDEFINED_COLORS.map {
				if (it.identity != io.antarescircuit.jabbah.draw.graphics.PredefinedColorIdentity.Yellow) it
				else io.antarescircuit.jabbah.draw.graphics.PredefinedColor(
					it.identity,
					it.color.copy(
						foregroundColor = io.antarescircuit.jabbah.draw.graphics.Color(202, 138, 4),
						textColor = io.antarescircuit.jabbah.draw.graphics.Color(113, 63, 18)
					)
				)
			}
		// The same orange-red selection as in light, so it can't be mistaken for yellow wires
		io.antarescircuit.antares.view.theme.DarculaThemeBuilder.selectionColor = io.antarescircuit.jabbah.draw.graphics.CompositeColor(
			io.antarescircuit.jabbah.draw.graphics.Color(255, 112, 67),
			io.antarescircuit.jabbah.draw.graphics.Color(74, 36, 24),
			io.antarescircuit.jabbah.draw.graphics.Color(255, 196, 174)
		)
		installWebThemeStyles()
		AntaresThemes.install(if (dark) DARK_THEME else LIGHT_THEME)

		dataController = GraphDataViewController()
		// A symbol is edited by hand from the first symbol edit on. Set as the commands run, also when undo replays
		// them, so that the flag (which decides whether the symbol is laid out automatically) matches every point
		// of the history, and replaying it lays out the symbol exactly where editing did.
		io.antarescircuit.jabbah.edit.command.CommandExecutionObserver.executed = { command ->
			if (editsSymbol(command) && !tools.isEditingInstanceSymbol) (dataController.data?.content as? MetaGraph)?.isManualContainer = true
		}
		dataController.view = WebApplicationDataView(::notifyChanged, onMessage)

		frame = io.antarescircuit.antares.view.AntaresFrameController(dataController)
		// At speeds that hide net and memory states while running, pausing shows them for inspection
		frame.applicationContextHolder.pausedShowsState = true
		// A speed stored by an older version may be below the lowest one offered now
		frame.applicationContextHolder.currentSystemSpeedCategory.systemSpeed.let { if (it.speed < MIN_SPEED) it.speed = MIN_SPEED }
		// A single step ends at a clock edge (see step)
		(scheduler as? SchedulerImpl)?.stepBreakpoint = ::stepEndsAt
		io.antarescircuit.jabbah.graph.ui.knob.KnobLauncherImpl.keepInView = true
		val panel = frame.graphPanelViewController
		val editViewController = panel.editViewController
		val navigationController = editViewController.graphNavigationViewController

		editView = WebGraphEditView(
			{ navigationController.navigationStackViewController },
			{ editViewController.drawingView },
			::notifyChanged
		)
		navigationController.navigationStackViewController.view = editView
		navigationController.navigationStackViewController.navigationStack.rootEntry = rootEntryFor(editView)
		navigationController.view = editView
		editViewController.view = editView
		val passive = WebPassiveViews(::notifyChanged)
		editViewController.scenarioViewController.view = WebScenarioView()
		editViewController.scenarioViewController.propertyPanelController.view = passive
		editViewController.usecaseViewController.view = WebUsecaseView()
		editViewController.usecaseViewController.propertyPanelController.view = passive

		val libraryViews = WebLibraryViews(::notifyChanged)
		panel.propertyPanelController.view = passive
		panel.libraryPanelController.libraryTreeViewController.view = libraryViews
		panel.libraryPanelController.libraryTreePanelController.view = libraryViews
		panel.libraryPanelController.view = libraryViews
		panel.desktopController.view = WebGraphDesktopView(::showMainItem, ::showChildItem, { vv, color, detached ->
			WebSideView.create(vv, color, detached, frame.applicationContextHolder, ::notifyChanged)
		}, ::updateSideViews)
		panel.issuesViewController.view = passive
		panel.logViewController.view = passive
		panel.graphHierarchyController.view = passive
		panel.view = WebGraphPanelView(editView, ::notifyChanged)

		frame.containerPanelController.view = WebContainerPanelView(
			::notifyChanged, { frame.containerPanelController }, { dataController },
			markChanged = {
				unsaved = true
				scheduleAutosave()
			},
		)
		frame.containerPanelController.propertyPanelController.view = passive
		frame.containerPanelController.symbolComparatorController.view = passive
		frame.containerPanelController.symbolComparatorController.libraryTreeViewController.view = WebLibraryViews {}
		frame.documentationPanelController.view = WebDocumentationPanelView(frame.documentationPanelController, ::notifyChanged)

		// Opens circuits requested via OpenContainerLibraryElementRequest
		OpenContainerLibraryElementAction(dataController, panel.libraryPanelController.libraryTreeViewController)

		library = WebLibrary(store, LOCAL_USER)
		properties = WebProperties({ editor }, { frame.containerPanelController.editor }, { isSymbolView })

		createActions()

		frame.view = WebAntaresFrame({ frame }, ::handleDisplayedViewChanged) { showChildItem(WebDocumentItem(WebItemKinds.MEMORY_CONTENTS, it)) }

		// Zoom doesn't post events, but the web UI displays the zoom factor. Panning alone needs no refresh.
		val symbolView = frame.containerPanelController.drawingView
		var lastZooms = editor.view.zoomFactor to symbolView.zoomFactor
		val viewListener = io.antarescircuit.jabbah.base.event.PropertyChangeListener<Any> { e ->
			if (e.name == io.antarescircuit.jabbah.draw.View.PROP_TRANSFORMATION) {
				val zooms = editor.view.zoomFactor to symbolView.zoomFactor
				if (zooms != lastZooms) {
					lastZooms = zooms
					notifyChanged()
				}
			}
		}
		editor.view.addPropertyChangeListener(viewListener)
		symbolView.addPropertyChangeListener(viewListener)
	}

	private fun createActions() {
		actions["undo"] = UndoAction()
		actions["redo"] = RedoAction()
		actions["cut"] = CutAction()
		actions["copy"] = CopyAction()
		actions["paste"] = PasteAction()
		actions["duplicate"] = DuplicateAction()
		actions["delete"] = DeleteAction()
		actions["selectAll"] = SelectAllAction()
		actions["rotateLeft"] = RotateAction(clockwise = false)
		actions["rotateRight"] = RotateAction(clockwise = true)
		actions["toFront"] = ToFrontAction()
		actions["toBack"] = ToBackAction()
		actions["group"] = GroupComponentsAction()
		actions["ungroup"] = UngroupComponentsAction()
	}

	private fun reportError(t: Throwable) {
		LOG.error("Unexpected error: ${t.message}")
		JsGlobal.consoleError(t.stackTraceToString())
		onMessage("error", Translations.getString("base.error.txt"), t.message ?: t.toString())
	}

	/** Runs [block], reporting any exception to the user instead of propagating it to the web application. */
	private fun <T> guarded(fallback: T, block: () -> T): T =
		try {
			block()
		} catch (t: Throwable) {
			reportError(t)
			fallback
		}

	/** Like [guarded], but a failure while simulating pauses the simulation visibly, see [failSimulation]. */
	private fun simulationGuarded(block: () -> Unit) =
		try {
			block()
		} catch (t: Throwable) {
			failSimulation(t)
		}

	/**
	 * Reports [t]; while simulating, also pauses the simulation, which may be broken now, and shows why in the
	 * simulation bar instead of going on as if it were running.
	 */
	private fun failSimulation(t: Throwable) {
		if (!::frame.isInitialized || !modeHolder.currentMode.isExecute()) {
			reportError(t)
			return
		}
		LOG.error("Simulation failed: ${t.message}")
		JsGlobal.consoleError(t.stackTraceToString())
		try {
			stopWatchingStep()
			scheduler.isSingleStepMode = false
			scheduler.systemSpeedCategory.systemSpeed.pause()
		} catch (_: Throwable) {
		}
		pauseReason = PauseReason("error", Translations.getString("web.simulation.internalError"))
		onMessage(
			"error",
			Translations.getString("web.simulation.failed.title"),
			Translations.getString("web.simulation.failed.msg", t.message ?: t.toString())
		)
		notifyChanged()
	}

	/**
	 * Why the simulation paused by itself: [kind] "issue", "error", "breakpoint", "step" (didn't settle) or "settled"
	 * (a step ended as no more events were due); [text] explains it.
	 */
	private class PauseReason(val kind: String, val text: String)

	private var pauseReason: PauseReason? = null

	/**
	 * Selects the components involved in [issue] (e.g. those of an oscillation) that the shown circuit contains, and
	 * brings them into view.
	 */
	private fun highlightIssue(issue: io.antarescircuit.jabbah.base.Issue) {
		val elements = (issue.data as? Collection<*>)?.filterIsInstance<io.antarescircuit.jabbah.graph.model.GraphElement>() ?: return
		val view = editor.view
		val graphView = view.drawing as? GraphView ?: return
		val views = elements.flatMap { graphView.getElementViews(it) }
		if (views.isEmpty()) return
		view.selectionManager.deselectAll()
		views.forEach { view.selectionManager.select(it) }
		io.antarescircuit.jabbah.draw.view.FocusDrawablePlayer.ensureVisible(views, view)
	}

	/** ---- Events */

	private fun handleEvent(event: Any) {
		// However a simulation ends (stopped, another item, project or library opened), the next one starts running
		if (event is io.antarescircuit.jabbah.graph.app.ApplicationModeEvent && ::frame.isInitialized) {
			pauseReason = null
			if (!modeHolder.currentMode.isExecute()) {
				resetStepping()
				restarting = false
			}
		}
		if (event is io.antarescircuit.jabbah.base.time.SystemSpeedPauseEvent && !event.isPaused) pauseReason = null
		// Scenario steps (with "Pause at steps") only stop single steps on the desktop. Here they also pause a running
		// simulation: their break event switches to single-step mode, in which the scheduler breaks before its next slot.
		// (Breakpoint components still only stop single steps, as their description says.)
		if (event is io.antarescircuit.jabbah.graph.view.ScenarioStepEvent && event.newStep != null && ::frame.isInitialized &&
			frame.applicationContextHolder.scenarioBreakpoints.enabled && modeHolder.currentMode.isExecute() &&
			!scheduler.isSingleStepMode && !scheduler.systemSpeedCategory.systemSpeed.isPaused
		) {
			scheduler.isSingleStepMode = true
			pauseReason = PauseReason("breakpoint", Translations.getString("web.simulation.scenarioStep"))
		}
		if (event is io.antarescircuit.jabbah.execution.scheduler.ExecutionStoppedOnIssueEvent && ::frame.isInitialized &&
			event.scheduler === scheduler && scheduler.systemSpeedCategory.systemSpeed.isPaused
		) {
			pauseReason = PauseReason("issue", displayName(event.issue.name))
			highlightIssue(event.issue)
		}
		if (event is io.antarescircuit.jabbah.app.ApplicationDataEvent) {
			manualSymbolAtOpen = (event.newData?.content as? MetaGraph)?.isManualContainer == true
			disposeReplaced(event.oldData?.content, event.newData?.content)
		}
		if (event is io.antarescircuit.jabbah.app.ApplicationDataContentEvent) disposeReplaced(event.oldContent, event.data.content)
		// Undoing without a replay doesn't run commands, so the flag is derived from the remaining history then
		if (event is CommandEvent && (event.type == CommandEventType.UNDO || event.type == CommandEventType.REDO)) updateManualSymbol()
		if (event is CommandEvent && event.type in DOCUMENT_CHANGES) {
			unsaved = true
			revision++
			updatePortCoincidenceWarnings()
			scheduleAutosave()
		}
		if (::library.isInitialized) library.handleEvent(event)
		// The live design checks follow edits, other circuits or documents opened, and the end of simulations
		if (::frame.isInitialized && (event is CommandEvent && event.type in DOCUMENT_CHANGES ||
				event is io.antarescircuit.jabbah.app.ApplicationDataEvent || event is io.antarescircuit.jabbah.graph.app.ApplicationModeEvent)
		) {
			analysis.scheduleCheck()
		}
		notifyChanged()
	}

	/**
	 * Disposes the edited copy of a circuit once another circuit or project is open, or an undo replay replaced it, so
	 * that its views stop listening to the event bus and models and the copy can be freed. The desktop keeps it (see
	 * `ApplicationDataViewController.data`). Other documents, e.g. truth tables, reuse replaced content in their undo.
	 */
	private fun disposeReplaced(old: io.antarescircuit.jabbah.io.Storable?, current: io.antarescircuit.jabbah.io.Storable?) {
		if (old is MetaGraph && old !== current) old.dispose()
	}

	/**
	 * Marks unconnected ports whose connection point coincides with another unconnected port or an open wire
	 * endpoint (mirroring desktop's PortViewCoincidenceCheck and extending it to open wire endpoints).
	 */
	private fun updatePortCoincidenceWarnings() {
		if (!::frame.isInitialized || isSymbolView) return
		val graphView = editor.view.drawing as? GraphView ?: return
		val unconnected = mutableListOf<io.antarescircuit.jabbah.graph.view.port.PortView<*>>()
		val openEndpoints = mutableListOf<Point2D>()
		graphView.getEdgeViews().forEach { ev ->
			if (ev.origin == null) openEndpoints.add(ev.originEndpointView.location)
			if (ev.destination == null) openEndpoints.add(ev.destinationEndpointView.location)
		}
		var changed = false
		graphView.getVerticeViews().forEach { vv ->
			vv.getPortViews().forEach { pv ->
				if (!pv.port.isConnected) {
					unconnected.add(pv)
				} else if (pv.coincidenceWarning) {
					pv.coincidenceWarning = false
					changed = true
				}
			}
		}
		// Grouped by connection point, so that large circuits with many open ports stay linear
		val points = unconnected.associateWith { it.owner?.getUnconnectedPortConnectionPoint(it.port) }
		val byPoint = points.entries.filter { it.value != null }.groupBy({ it.value!! }, { it.key })
		val endpoints = openEndpoints.toHashSet()
		unconnected.forEach { pv ->
			val pt = points[pv]
			val warn = pt != null && (pt in endpoints || byPoint[pt].orEmpty().any { it.owner !== pv.owner })
			if (pv.coincidenceWarning != warn) {
				pv.coincidenceWarning = warn
				changed = true
			}
		}
		if (changed) graphView.validate()
	}

	/** ---- Feature modules */

	private val context by lazy {
		WebEditorContext(
			dataController = { dataController },
			frame = { frame },
			library = { library },
			notifyChanged = ::notifyChanged,
			message = onMessage,
			saveNow = { saveNow() },
			openItem = { openItem(it) },
			openItemKeepingIssues = { openItem(it, keepIssues = true) },
			reopen = ::reopen,
			document = { document },
			dialog = { dialog },
			guardedAny = { fallback, block -> guarded(fallback, block) },
		)
	}

	/** Memory contents (RAM/ROM/lookup table) and memory library items. */
	val memory: WebMemory by lazy { WebMemory(context) }

	/** Truth tables, boolean expressions, circuit analysis and synthesis. */
	val truthTables: WebTruthTables by lazy { WebTruthTables(context) }

	/** Finite state machines. */
	val fsm: WebFsm by lazy { WebFsm(context) }

	/** Test cases, scenarios and use cases. */
	val testcases: WebTestcases by lazy { WebTestcases(context) }

	/** HDL export, circuit parameters and images. */
	val hdl: WebHdl by lazy { WebHdl(context) }

	/** Images of the project. */
	val images: WebImages by lazy { WebImages(context) }

	/** Documentation of circuits and sub-circuits. */
	val docs: WebDocs by lazy { WebDocs(context) }

	/** Find in the circuit. */
	val find: WebFind by lazy { WebFind(context) }

	/** Unconnected ports, issues, log, statistics, propagation delay, global tunnels and hierarchy. */
	val analysis: WebAnalysis by lazy { WebAnalysis(context) }

	/** Drawing tools, grid and snap, gate types, sub-circuit extraction and symbols, port renaming. */
	val tools: WebTools by lazy { WebTools(context) }

	/** Project tree (folders, moving items), project/library properties and user libraries. */
	val libraryManager: WebLibraries by lazy { WebLibraries(context) }

	/** The AI circuit assistant. */
	val ai: WebAi by lazy { WebAi(context) }

	/** Help pages of the user manual. */
	val help: WebHelp by lazy { WebHelp(context) }

	/** Posters of the project's circuits. */
	val poster: WebPoster by lazy { WebPoster(context) }

	/** Simulation options and view toggles. */
	val simulation: WebSimulation by lazy { WebSimulation(context) }

	/** SVG, raster image, VCD and circuit bundle export. */
	val exporter: WebExport by lazy { WebExport(context) }

	/** ---- Canvas binding */

	/** Binds the canvas displaying the circuit. */
	fun bindCanvas(surface: CanvasSurface) {
		mainCanvas = CanvasJs(surface, editor.view)
		// A clock's dial closes when the pointer leaves it; a press elsewhere or Escape close it too, also on touch screens
		val dialCloser = object : io.antarescircuit.jabbah.base.event.MouseAdapter() {
			private fun closeIfOutside(e: io.antarescircuit.jabbah.base.event.MouseEvent, moved: Boolean) {
				val p = editor.view.viewToModel(Point2D(e.x.toDouble(), e.y.toDouble()))
				io.antarescircuit.jabbah.graph.ui.knob.KnobLauncherImpl.hideIfOutside(p.x, p.y, moved)
			}
			override fun mousePressed(e: io.antarescircuit.jabbah.base.event.MouseEvent) = closeIfOutside(e, false)
			// Also when the pointer jumps away or leaves the canvas, which the dial itself may not notice
			override fun mouseMoved(e: io.antarescircuit.jabbah.base.event.MouseEvent) = closeIfOutside(e, true)
			override fun mouseExited(e: io.antarescircuit.jabbah.base.event.MouseEvent) =
				io.antarescircuit.jabbah.graph.ui.knob.KnobLauncherImpl.cancel()
		}
		mainCanvas!!.addMouseListener(dialCloser)
		mainCanvas!!.addMouseMotionListener(dialCloser)
		mainCanvas!!.addKeyListener(object : io.antarescircuit.jabbah.base.event.KeyListener {
			override fun keyTyped(e: io.antarescircuit.jabbah.base.event.KeyEvent) {}
			override fun keyReleased(e: io.antarescircuit.jabbah.base.event.KeyEvent) {}
			override fun keyPressed(e: io.antarescircuit.jabbah.base.event.KeyEvent) {
				if (e.key == io.antarescircuit.jabbah.base.event.KeyEvent.VK_ESCAPE) io.antarescircuit.jabbah.graph.ui.knob.KnobLauncherImpl.cancel()
			}
		})
		surface.events.addEventListener("focus", { activateMainView() })
		surface.events.addEventListener("mousedown", { activateMainView() })
		library.bindDropTarget(mainCanvas!!, { editor }, ::canPlace)
		DrawViewModule.viewManager.activeView = editView
	}

	/** Paint counts and times of the circuit canvas as JSON, for performance measurements. */
	fun renderStats(): String = mainCanvas?.renderStats() ?: "null"

	/** Current simulated time in nanoseconds, for performance measurements. */
	fun simTimeNanos(): Double = if (::frame.isInitialized) scheduler.executionTime.toDouble() else 0.0

	/** Binds the canvas displaying the symbol (container) of the circuit. */
	fun bindSymbolCanvas(surface: CanvasSurface) {
		containerCanvas = CanvasJs(surface, frame.containerPanelController.drawingView)
	}

	private fun activateMainView() {
		if (!isSymbolView && DrawViewModule.viewManager.activeView !== editView) {
			DrawViewModule.viewManager.activeView = editView
		}
	}

	/** In a circuit only shapes and texts can be grouped, not components or wires (see `GraphViewAppService.group`). */
	private fun canGroupSelection(): Boolean =
		isSymbolView || editor.view.drawing !is GraphView ||
			editor.view.selectionManager.selection.all { it is io.antarescircuit.jabbah.graph.view.GraphElementViewWrapper }

	/** The circuit whose symbol was last zoomed to fit on showing it. */
	private var symbolFittedFor: String? = null

	/** Whether the open circuit's symbol was stored as edited by hand when it was opened. */
	private var manualSymbolAtOpen = false

	/** A command run while the symbol is shown that changes the symbol (not e.g. the circuit's documentation). */
	private fun editsSymbol(command: io.antarescircuit.jabbah.edit.Command): Boolean {
		if (!command.hasTag(GraphFrameController.EDIT_CONTAINER_TAG)) return false
		val target = (command as? io.antarescircuit.jabbah.edit.command.AbstractDrawingViewCommand)?.targetDrawing
			?: (command as? io.antarescircuit.jabbah.edit.command.AbstractCommand)?.editor?.drawing
		return target is io.antarescircuit.jabbah.graph.container.ContainerDrawing
	}

	/**
	 * After an undo or redo without a replay (which sets the flag as its commands run), clears the circuit's
	 * manual-symbol flag if no symbol edit is left. It only ever clears it when that is certain: not if the symbol was
	 * stored as hand-edited, not if the history no longer reaches back to the opening, and not while a placed
	 * sub-circuit's symbol is edited (the history then shows that edit).
	 */
	private fun updateManualSymbol() {
		val metaGraph = dataController.data?.content as? MetaGraph ?: return
		val commandManager = editor.commandManager
		if (tools.isEditingInstanceSymbol) return
		if (commandManager.any { editsSymbol(it) }) {
			metaGraph.isManualContainer = true
		} else if (!manualSymbolAtOpen && (commandManager as? io.antarescircuit.jabbah.edit.command.SourcingCommandManager)?.isHistoryDiscarded == false) {
			metaGraph.isManualContainer = false
		}
	}

	/** The circuit's inputs and outputs that have no pin on its symbol, e.g. added after the symbol was edited by hand. */
	private fun portsWithoutPins(): List<io.antarescircuit.jabbah.graph.view.GraphPortView<*>> {
		val c = frame.containerPanelController
		val drawing = c.containerDrawing ?: return emptyList()
		val graphView = c.graphView ?: return emptyList()
		return graphView.getGraphPortViews().filter { v -> v.model.name.let { it != null && drawing.getPortViewComponent(it) == null } }
	}

	/**
	 * Adds pins for [portsWithoutPins] to the symbol, below the pins of their side, as symbol edits (so they can be
	 * undone and are replayed by undo). The desktop lists such ports in a tree to place them by hand.
	 */
	fun addMissingSymbolPins() = guarded(Unit) {
		val c = frame.containerPanelController
		val drawing = c.containerDrawing ?: return@guarded
		val graph = c.graphView?.graph ?: return@guarded
		if (!isSymbolView || !c.editable) return@guarded
		// Ports the symbol's model already has (an inconsistent imported symbol) can't get a second pin
		val modelPorts = drawing.model.getPorts().mapNotNull { it.name }.toSet()
		val missing = portsWithoutPins().filter { it.model.name !in modelPorts }
		if (missing.isEmpty()) return@guarded
		val usedIds = drawing.model.getPorts().map { it.portId }.toMutableSet()
		val grid = io.antarescircuit.jabbah.graph.container.AbstractContainerDrawingFiller.GRID.toDouble()
		val dist = io.antarescircuit.jabbah.graph.container.AbstractContainerDrawingFiller.PIN_DIST.toDouble()
		val snap = { v: Double -> kotlin.math.round(v / grid) * grid }
		val pins = drawing.drawables.filterIsInstance<io.antarescircuit.jabbah.graph.container.PortViewComponent>()
		val box = drawing.drawables.filter { it !is io.antarescircuit.jabbah.graph.container.OriginIndicator }
			.map { it.boundingBox }.reduceOrNull { a, b -> io.antarescircuit.jabbah.base.geom.Rectangle2D(a).add(b) }
		// Inputs on the left, outputs on the right of the drawing, at least a few pin distances apart
		val left = snap(box?.minX ?: 0.0)
		val right = maxOf(snap(box?.maxX ?: 0.0), left + 4 * dist)
		val commandManager = c.editor.commandManager
		commandManager.beginTransaction("edit.command.add", c.drawingView)
		try {
			for (input in listOf(true, false)) {
				val side = pins.filter { it.port.portType.isInput == input }
				val x = side.firstOrNull()?.location?.x ?: if (input) left else right
				// Below all pins, so that no connection point is shared even if pins were moved to the other side
				var y = pins.maxOfOrNull { it.location.y }?.plus(dist) ?: snap(box?.minY ?: 0.0)
				y += if (input) 0.0 else dist * missing.count { it.model.portType.isInput }
				for (portView in missing.filter { it.model.portType.isInput == input }) {
					val port = io.antarescircuit.jabbah.graph.model.module.GraphModelModule.portFactory.createSubGraphPort(portView.model, graph.type)
					val direction = if (input) io.antarescircuit.jabbah.base.geom.Direction.WEST else io.antarescircuit.jabbah.base.geom.Direction.EAST
					val view = io.antarescircuit.jabbah.graph.view.module.GraphViewModule.portViewFactory.createPortView(port, direction)
					val pin = io.antarescircuit.jabbah.graph.view.module.GraphViewModule.portViewFactory.createPortViewComponent(view)
					pin.location = Point2D(x, y)
					// Parent circuits connect sub-circuit pins by id. A fresh random id (kept by the command, so replays
					// reuse it) is never a live pin's id and practically never that of a removed pin, which would silently
					// move a parent's wire to the new pin (the generated layouts' "highest + 1" can do that).
					var stableId: Int
					do stableId = kotlin.random.Random.nextInt(STABLE_PORT_ID_BASE, Int.MAX_VALUE) while (!usedIds.add(stableId))
					val customizer = object : io.antarescircuit.jabbah.edit.app.ComponentCustomizer {
						override fun customizeAddedComponent(component: io.antarescircuit.jabbah.edit.Component, drawing: io.antarescircuit.jabbah.edit.Drawing<*>) {
							(component as? io.antarescircuit.jabbah.graph.container.PortViewComponent)?.port?.portId = stableId
						}
					}
					@Suppress("UNCHECKED_CAST")
					commandManager.execute(io.antarescircuit.jabbah.edit.editor.AddCommand(
						c.drawingView as io.antarescircuit.jabbah.edit.DrawingView<io.antarescircuit.jabbah.edit.Component, io.antarescircuit.jabbah.edit.Drawing<in io.antarescircuit.jabbah.edit.Component>>,
						pin, customizer,
					))
					y += dist
				}
			}
			commandManager.commitTransaction()
		} catch (t: Throwable) {
			// A failing command rolls the transaction back itself
			if (commandManager.isInTransaction) commandManager.rollbackTransaction()
			throw t
		}
	}

	private val isSymbolView get() = frame.displayedView == GraphFrameController.DisplayedView.Container

	private fun handleDisplayedViewChanged() {
		if (mainCanvas == null) return
		val symbol = isSymbolView
		editor.active = !symbol && dataController.data != null && !modeHolder.currentMode.isExecute()
		frame.containerPanelController.active = symbol
		DrawViewModule.viewManager.activeView = if (symbol) frame.containerPanelController.drawingView else editView
		modeHolder.updateEditorEditability()
		if (!symbol) updatePortCoincidenceWarnings()
		notifyChanged()
	}

	/** Shows either the circuit (`false`) or its symbol (`true`). */
	fun showSymbol(symbol: Boolean) = guarded(Unit) {
		if (symbol) {
			frame.viewContainerAction.execute(actionEvent("symbol"))
			// Symbols are small: show the whole one, clear of the controls over the canvas, the first time for a
			// circuit (later the zoom stays as the user left it)
			val uuid = (dataController.data?.content as? MetaGraph)?.uuid?.id
			if (uuid != symbolFittedFor) {
				symbolFittedFor = uuid
				frame.containerPanelController.editor.view.zoomStrategy = ZoomStrategy.FIT_MAX_NORMAL
			}
		} else {
			frame.viewDesktopAction.execute(actionEvent("circuit"))
		}
	}

	/**
	 * Replaces the circuit's hand-edited symbol by a generated one, like the desktop's "Generate symbol". This can't be
	 * undone: the undo history starts anew (the desktop saves, which also resets it), as replaying it would bring back
	 * the hand-edited symbol.
	 */
	fun resetSymbol() = guarded(Unit) {
		val metaGraph = dataController.data?.content as? MetaGraph ?: return@guarded
		if (!isSymbolView || !frame.containerPanelController.editable || modeHolder.currentMode.isExecute()) return@guarded
		frame.containerPanelController.view.generateContainerDrawing()
		metaGraph.isManualContainer = false
		manualSymbolAtOpen = false
		editor.commandManager.reset()
		unsaved = true
		saveNow()
		frame.containerPanelController.editor.view.zoomStrategy = ZoomStrategy.FIT_MAX_NORMAL
		notifyChanged()
	}

	/** ---- State */

	/**
	 * What wiring does now, e.g. "Release mouse to connect wire" or why it can't connect; `null` otherwise. Wiring
	 * temporarily replaces the selection tool's general tip, which the web app shows its own way.
	 */
	private fun wiringStatus(): String? {
		if (modeHolder.currentMode.isExecute()) return null
		val status = io.antarescircuit.jabbah.base.Status[io.antarescircuit.jabbah.base.StatusType.Tool] ?: return null
		return status.takeUnless { it.startsWith(Translations.getString("edit.tool.select.zoom.text")) }
	}

	/** Returns the current editor state as JSON. */
	fun state(): String = guarded("{}") {
		val data = dataController.data
		val metaGraph = data?.content as? MetaGraph
		val savable = data?.savable as? LibrarySavable
		val project = LibraryModule.libraryHolder.l
		val projectKind = if (project is Project) "project" else "library"
		val selection = editor.view.selectionManager.selection
		val commandManager = editor.commandManager
		val entries = mutableListOf<NavigationStackEntry<GraphView>>()
		navigationStack.iterator().forEach { entries.add(it) }

		toJson(jObj {
			"mode" to (if (restarting || modeHolder.currentMode.isExecute()) "simulate" else "edit")
			"paused" to scheduler.systemSpeedCategory.systemSpeed.isPaused
			"stepping" to (scheduler.isSingleStepMode && !scheduler.systemSpeedCategory.systemSpeed.isPaused)
			"stepTarget" to stepTarget
			"stepCyclesLeft" to stepCyclesLeft
			"pauseReason" to pauseReason?.let { r -> jObj { "kind" to r.kind; "text" to r.text } }
			// A stop after a single step is just a pause, unless the step wasn't done yet: running to a breakpoint, or
			// through clock cycles that a breakpoint interrupted
			"inBreakpoint" to (scheduler.isInBreakpoint &&
				(!scheduler.isSingleStepMode || stepTarget == "breakpoint" || stepTarget == "cycle" && stepCyclesLeft > 0))
			"speed" to frame.applicationContextHolder.currentSystemSpeedCategory.systemSpeed.speed
			"speedCategory" to frame.applicationContextHolder.currentSystemSpeedCategory.systemSpeedCategory.toString()
			"view" to (if (isSymbolView) "symbol" else "circuit")
			"symbolManual" to (isSymbolView && (dataController.data?.content as? MetaGraph)?.isManualContainer == true)
			"missingPins" to jArrStr(if (isSymbolView) portsWithoutPins().mapNotNull { it.model.name } else emptyList())
			"canUndo" to commandManager.canUndo()
			"canRedo" to commandManager.canRedo()
			"undoLabel" to commandManager.getUndoDescription()
			"redoLabel" to commandManager.getRedoDescription()
			"revision" to revision
			"saving" to (saving || autosaveTimer != null)
			"project" to project?.let { p -> jObj { "uuid" to p.uuid.id; "name" to p.name.value; "kind" to projectKind } }
			"circuit" to (if (metaGraph != null && savable != null) jObj {
				"uuid" to metaGraph.uuid.id
				"name" to displayName(metaGraph.name)
				"type" to metaGraph.graph.model?.type?.toString()
				"editable" to savable.editable
			} else null)
			"breadcrumbs" to jArrStr(entries.map { it.name })
			// The sub-circuit looked into, if the project has it (so it can be opened for editing)
			"subCircuit" to entries.takeIf { it.size > 1 }?.last()?.content?.drawing?.graph?.uuid?.id?.takeIf { library.item(it) != null }
			"editable" to (editView.editable && entries.size <= 1)
			"selectionCount" to selection.size
			"componentCount" to editor.view.drawing.drawables.size
			"zoom" to (if (isSymbolView) frame.containerPanelController.drawingView else editor.view).zoomFactor
			"actions" to jObj {
				for ((name, action) in actions) {
					// Paste needs something copied in this tab (content from elsewhere arrives with the browser's paste event)
					name to (action.enabled && (name != "group" || canGroupSelection()) && (name != "paste" || Clipboard.getStringContents() != null))
				}
			}
			"issues" to analysis.issueCount()
			"toolStatus" to wiringStatus()
			"sideViews" to jArr(sideViews.map { v ->
				val title = v.title
				val color = v.contextColor?.foregroundColor?.let { c -> "rgb(${c.red},${c.green},${c.blue})" }
				jObj {
					"id" to v.id
					"title" to title
					"color" to color
				}
			})
			"canOpenInSideView" to (editor.view.selectionManager.selection.singleOrNull() is io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView<*>)
			"document" to documentState()
			"dialog" to dialog?.let { d -> jObj { "kind" to d.kind } }
		})
	}

	private fun documentState(): JsonObject? {
		val item = openLibraryItem ?: return null
		val doc = document ?: return null
		val kind = doc.kind
		val uuid = WebItemKinds.uuidOf(item)
		val name = displayName(item.name.value)
		val editable = (dataController.data?.savable?.editable ?: false) && !modeHolder.currentMode.isExecute()
		return jObj {
			"kind" to kind
			"uuid" to uuid
			"name" to name
			"editable" to editable
		}
	}

	/** ---- Edit actions */

	private fun actionEvent(name: String) = ActionEvent(null, this, 0, name, System.currentTimeMillis())

	/** Executes an edit action by name, see [createActions]. Returns `false` if the action is unknown or disabled. */
	fun perform(name: String): Boolean = guarded(false) {
		val action = actions[name] ?: return@guarded false
		if (!action.enabled) return@guarded false
		action.execute(actionEvent(name))
		// Copying changes nothing else, but enables Paste
		if (name == "copy") notifyChanged()
		true
	}

	/**
	 * Undoes the last command. Unlike the shared undo action this also works for documents (truth tables, …),
	 * which have no active drawing view.
	 */
	fun undo() = guarded(Unit) {
		if (document == null) keepingSelection { perform("undo") } else if (editor.commandManager.canUndo()) editor.commandManager.undo()
		notifyChanged()
	}

	/** Redoes the last undone command, see [undo]. */
	fun redo() = guarded(Unit) {
		if (document == null) keepingSelection { perform("redo") } else if (editor.commandManager.canRedo()) editor.commandManager.redo()
		notifyChanged()
	}

	/** The editor of the circuit or symbol shown. */
	private val shownEditor get() = if (isSymbolView) frame.containerPanelController.editor else editor

	/**
	 * Runs [block] (undo or redo, which rebuild the drawing) and selects what it brought back, like a deleted part,
	 * or else the components selected before again, as far as they still exist, so that e.g. nudging can go on after
	 * undoing a step.
	 */
	private fun keepingSelection(block: () -> Unit) {
		val e = shownEditor
		val ids = e.view.selectionManager.selection.mapTo(HashSet()) { it.id }
		val existing = e.drawing.drawables.mapTo(HashSet()) { it.id }
		block()
		val selection = e.view.selectionManager
		val restored = e.drawing.drawables.filter { it.id !in existing }
		val components = restored.ifEmpty { e.drawing.drawables.filter { it.id in ids } }
		if (components.isEmpty() || components.toSet() == selection.selection.toSet()) return
		selection.deselectAll()
		selection.select(components)
	}

	/**
	 * Pastes the clipboard centered at ([x], [y]) in CSS pixels on the canvas, e.g. where the context menu was
	 * opened. Returns whether something was pasted.
	 */
	fun pasteAt(x: Double, y: Double): Boolean = guarded(false) {
		val view = shownEditor.view
		val service = EditModule.copyPasteService as? GraphViewCopyPasteService
		service?.pasteLocation = view.viewToModel(Point2D(x * view.devicePixelRatio, y * view.devicePixelRatio))
		try {
			perform("paste")
		} finally {
			service?.pasteLocation = null
		}
	}

	/** Makes [text] (e.g. from a browser paste event) the content to be pasted and pastes it. */
	fun pasteText(text: String): Boolean {
		Clipboard.setLocalContents(text)
		return perform("paste")
	}

	fun zoomIn() = zoomBy(1.25)

	fun zoomOut() = zoomBy(0.8)

	/** Zooms around the center; the navigator keeps the zoom within its limits. */
	private fun zoomBy(factor: Double) = guarded(Unit) {
		val view = DrawViewModule.viewManager.activeView?.view ?: editor.view
		view.zoomStrategy = ZoomStrategy.NONE
		view.navigator.multiplyZoomFactor(factor)
	}

	private val activeView get() = DrawViewModule.viewManager.activeView?.view ?: editor.view

	/** The component at ([x], [y]) in CSS pixels on the canvas of the circuit or symbol shown. */
	private fun componentAt(x: Double, y: Double): Component? {
		val e = shownEditor
		val view = e.view
		val p = view.viewToModel(Point2D(x * view.devicePixelRatio, y * view.devicePixelRatio))
		return e.drawing.getDrawableAt(p.x, p.y)
	}

	/**
	 * Prepares the context menu at [x]/[y] (CSS pixels on the canvas) like a click there and tells what it is for:
	 * - `component`: the component under the pointer becomes the selection, unless it is already selected (then the
	 *   whole selection stays);
	 * - `canvas`: there is nothing, and the selection is cleared;
	 * - `subCircuit`: while simulating, a sub-circuit is under the pointer (see [openSubCircuitAt]);
	 * - `memory`: while simulating, a RAM, ROM or lookup table is under the pointer (see [openContentsAt]);
	 * - `simulation`: while simulating, anything else.
	 */
	fun selectForContextMenu(x: Double, y: Double): String = guarded("simulation") {
		val component = componentAt(x, y)
		if (modeHolder.currentMode.isExecute()) {
			return@guarded when (component) {
				is io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView<*> -> "subCircuit"
				is io.antarescircuit.antares.view.addressable.MemoryContentsOpener -> "memory"
				else -> "simulation"
			}
		}
		val selection = shownEditor.view.selectionManager
		if (component == null) {
			selection.deselectAll()
		} else if (!selection.isSelected(component)) {
			selection.deselectAll()
			selection.select(component)
		}
		notifyChanged()
		if (component == null) "canvas" else "component"
	}

	/** Opens the contents of the RAM, ROM or lookup table at ([x], [y]) (CSS pixels on the canvas), like double-clicking it. */
	fun openContentsAt(x: Double, y: Double) = guarded(Unit) {
		val opener = componentAt(x, y) as? io.antarescircuit.antares.view.addressable.MemoryContentsOpener ?: return@guarded
		@Suppress("UNCHECKED_CAST")
		opener.openContents(shownEditor.view as io.antarescircuit.jabbah.edit.DrawingView<GraphElementView<*>, GraphView>)
		notifyChanged()
	}

	/** Opens the sub-circuit at ([x], [y]) (CSS pixels on the canvas), in place or in a separate view ([newView]). */
	fun openSubCircuitAt(x: Double, y: Double, newView: Boolean) = guarded(Unit) {
		val subCircuit = componentAt(x, y) as? io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView<*> ?: return@guarded
		BaseModule.eventBus.post(io.antarescircuit.jabbah.graph.view.vertice.OpenSubGraphRequest(subCircuit, newView = newView, quickMode = false))
	}

	/** Zooms and pans the view shown so that the selected components fill it, up to [MAX_SELECTION_ZOOM]. */
	fun zoomToSelection() = guarded(Unit) {
		val view = shownEditor.view
		val components = view.selectionManager.selection
		if (components.isEmpty()) return@guarded
		val box = io.antarescircuit.jabbah.base.geom.Rectangle2D(components.first().boundingBox)
		components.forEach { box.add(it.boundingBox) }
		val area = view.space.area
		val inset = 2.0 * SELECTION_ZOOM_MARGIN * view.devicePixelRatio
		val fit = minOf((area.width - inset) / box.width.coerceAtLeast(1.0), (area.height - inset) / box.height.coerceAtLeast(1.0))
		val zoom = fit.coerceAtMost(MAX_SELECTION_ZOOM * view.devicePixelRatio).coerceAtMost(view.navigator.maxZoomFactor)
		if (!(zoom > 0.0)) return@guarded
		view.zoomStrategy = ZoomStrategy.NONE
		view.navigator.translate(io.antarescircuit.jabbah.draw.view.ZoomedPointTranslation(box.center, area.center, zoom))
	}

	/** The bounds of the single selected component in CSS pixels on its canvas, as JSON, or `null`. */
	fun selectionBounds(): String = guarded("null") {
		val e = if (isSymbolView) frame.containerPanelController.editor else editor
		val view = e.view
		val component = view.selectionManager.selection.singleOrNull() ?: return@guarded "null"
		val box = component.boundingBox
		val dpr = view.devicePixelRatio
		val p1 = view.modelToView(io.antarescircuit.jabbah.base.geom.Point2D(box.minX, box.minY))
		val p2 = view.modelToView(io.antarescircuit.jabbah.base.geom.Point2D(box.maxX, box.maxY))
		toJson(jObj {
			"x" to p1.x / dpr
			"y" to p1.y / dpr
			"width" to (p2.x - p1.x) / dpr
			"height" to (p2.y - p1.y) / dpr
		})
	}

	fun zoomAt(factor: Double, x: Double, y: Double) = guarded(Unit) {
		activeCanvas?.zoomAt(factor, x, y)
	}

	/** Pans the active view by ([dx], [dy]) CSS pixels. */
	fun panBy(dx: Double, dy: Double) = guarded(Unit) {
		activeCanvas?.panBy(dx, dy)
	}

	private val activeCanvas: CanvasJs? get() = activeView.canvas as? CanvasJs

	fun zoomToFit() = guarded(Unit) {
		(DrawViewModule.viewManager.activeView?.view ?: editor.view).zoomStrategy = ZoomStrategy.FIT_MAX_NORMAL
	}

	fun zoomToNormal() = guarded(Unit) {
		(DrawViewModule.viewManager.activeView?.view ?: editor.view).zoomStrategy = ZoomStrategy.NORMAL
	}

	/** Navigates back to the sub-circuit at stack position [index] (0 is the root circuit). */
	fun navigateTo(index: Int) = guarded(Unit) {
		navigationStack.entry(index)?.let { navigationStack.navigateBackTo(it) }
	}

	/** ---- Simulation */

	/** Starts or stops the simulation. Returns false if it could not start, e.g. because of design errors. */
	fun setSimulating(simulating: Boolean): Boolean = guarded(false) {
		stopWatchingStep()
		if (simulating && dataController.data == null) return@guarded false
		if (simulating) saveNow()
		// The user has seen the circuit: the bars that change with the mode must not fit it to the view again, also not
		// right after opening it, while the opening fit still adapts to the settling layout (see CanvasJs.SETTLE_MS)
		shownEditor.view.zoomStrategy = ZoomStrategy.NONE
		modeHolder.setMode(if (simulating) ApplicationMode.EXECUTE else ApplicationMode.EDIT) {}
		!simulating || modeHolder.currentMode != ApplicationMode.EDIT
	}

	/** Lets the next simulation start running, also when the last one was paused or stepped. */
	private fun resetStepping() {
		scheduler.isSingleStepMode = false
		val speed = scheduler.systemSpeedCategory.systemSpeed
		if (speed.isPaused) speed.resume()
	}

	/** Pauses or resumes; resuming leaves single-step mode, so the simulation runs on. */
	fun togglePause() = simulationGuarded {
		stopWatchingStep()
		if (scheduler.systemSpeedCategory.systemSpeed.isPaused) scheduler.isSingleStepMode = false
		frame.graphPanelViewController.pauseOrResumeAction.execute(actionEvent("pause"))
	}

	/**
	 * Runs the simulation to the [target] and pauses there:
	 * - "cycle": through [cycles] rising clock edges, pausing once the last one has settled (before the falling edge
	 *   that follows), so each step shows what a clock cycle changed;
	 * - "edge": to the next clock edge, rising or falling;
	 * - "breakpoint": on until a breakpoint (or with soft breakpoints, a change in the shown circuit).
	 * Breakpoints end every step. The desktop toggles a single-step mode instead, in which each resume runs to the next
	 * breakpoint; here the mode is on while stepping and [togglePause] turns it off. A step to a clock edge that makes
	 * no progress within [MAX_STEP_MILLIS], or after which nothing is left to simulate, pauses anyway, so stepping
	 * never turns into running.
	 */
	fun step(target: String = "cycle", cycles: Int = 1) = simulationGuarded {
		if (!modeHolder.currentMode.isExecute()) return@simulationGuarded
		val speed = scheduler.systemSpeedCategory.systemSpeed
		if (scheduler.isQueueEmpty) {
			// Nothing to simulate: running would only let time pass
			stopWatchingStep()
			if (!speed.isPaused) speed.pause()
			pauseReason = PauseReason("settled", "")
			notifyChanged()
			return@simulationGuarded
		}
		stepTarget = target
		stepCyclesLeft = if (target == "cycle") cycles.coerceIn(1, MAX_STEP_CYCLES) else 0
		stepRose = false
		scheduler.isSingleStepMode = true
		pauseReason = null
		if (speed.isPaused) speed.resume()
		watchStep(JsGlobal.dateNow())
	}

	/** What the running or last step runs to, see [step]. */
	private var stepTarget = "cycle"

	/** The rising clock edges a "cycle" step still has to run through. */
	private var stepCyclesLeft = 0

	/** Whether a "cycle" step ran through a rising clock edge since it last stopped or counted a cycle. */
	private var stepRose = false

	/** When a step last made progress (a cycle), for [watchStep]. */
	private var stepProgress = 0.0

	/**
	 * Whether a single step ends before [actor] acts, see [step]. A clock about to rise doesn't end a "cycle" step;
	 * one about to fall after a rising edge counts a cycle, and ends the step after the last.
	 */
	private fun stepEndsAt(actor: io.antarescircuit.jabbah.execution.actor.Actor): Boolean {
		if (actor !is io.antarescircuit.antares.model.input.Clock) return false
		return when (stepTarget) {
			"edge" -> true
			"cycle" -> when {
				!actor.isOn -> {
					stepRose = true
					false
				}
				stepRose -> {
					stepRose = false
					stepProgress = JsGlobal.dateNow()
					stepCyclesLeft = (stepCyclesLeft - 1).coerceAtLeast(0)
					notifyChanged()
					stepCyclesLeft == 0
				}
				else -> false
			}
			else -> false
		}
	}

	/**
	 * Starts the simulation over from time 0. The editor briefly leaves simulate mode (stopping the scheduler always
	 * does), but the page keeps seeing simulate mode meanwhile, so it doesn't flash the editing tools. The circuit can't
	 * change while simulating, so the design check that starting runs passes again.
	 */
	fun restart() = simulationGuarded {
		if (!modeHolder.currentMode.isExecute()) return@simulationGuarded
		stopWatchingStep()
		modeHolder.setMode(ApplicationMode.EDIT)
		// Set after stopping, as any later switch to edit mode clears it (see handleEvent): also when starting fails
		restarting = true
		modeHolder.setMode(ApplicationMode.EXECUTE) {
			restarting = false
			notifyChanged()
		}
		// The start is refused, e.g. by a design error
		if (!modeHolder.currentMode.isExecute()) restarting = false
	}

	/** `true` while [restart] starts the simulation again; the page keeps seeing simulate mode meanwhile. */
	private var restarting = false

	private var stepWatch: Int? = null

	private fun stopWatchingStep() {
		stepWatch?.let { JsGlobal.clearTimeout(it) }
		stepWatch = null
	}

	/**
	 * Ends the running single step if nothing is left to simulate, or if a step to a clock edge doesn't get to one
	 * within [MAX_STEP_MILLIS] of its start or of its last cycle, see [step].
	 */
	private fun watchStep(started: Double) {
		stopWatchingStep()
		stepProgress = started
		watchStepLater()
	}

	private fun watchStepLater() {
		stepWatch = JsGlobal.setTimeout({
			stepWatch = null
			val speed = scheduler.systemSpeedCategory.systemSpeed
			if (modeHolder.currentMode.isExecute() && scheduler.isSingleStepMode && !speed.isPaused) {
				val reason = when {
					scheduler.isQueueEmpty -> PauseReason("settled", "")
					stepTarget != "breakpoint" && JsGlobal.dateNow() - stepProgress > MAX_STEP_MILLIS ->
						PauseReason("step", Translations.getString("web.simulation.noClockEdge"))
					else -> null
				}
				if (reason == null) {
					watchStepLater()
				} else {
					speed.pause()
					pauseReason = reason
					notifyChanged()
				}
			}
		}, 50)
	}

	fun setSpeed(speed: Int) = simulationGuarded {
		frame.applicationContextHolder.currentSystemSpeedCategory.systemSpeed.speed = speed.coerceIn(MIN_SPEED, SystemSpeed.MAX_SPEED)
	}

	/**
	 * Styles of the canvas themes that match the page: tooltips like its popovers (instead of the desktop's yellow
	 * bubbles), and a solid accent frame around the part that the keyboard operates.
	 */
	private fun installWebThemeStyles() {
		val font = io.antarescircuit.antares.view.theme.AbstractAntaresThemeBuilder.TOOLTIP_FONT
		val thin = io.antarescircuit.jabbah.draw.graphics.Stroke(1f)
		val focus = io.antarescircuit.jabbah.draw.graphics.Stroke(3f)
		fun color(r: Int, g: Int, b: Int) = io.antarescircuit.jabbah.draw.graphics.Color(r, g, b)
		fun style(fg: io.antarescircuit.jabbah.draw.graphics.Color, bg: io.antarescircuit.jabbah.draw.graphics.Color? = null,
			text: io.antarescircuit.jabbah.draw.graphics.Color? = null, stroke: io.antarescircuit.jabbah.draw.graphics.Stroke) =
			io.antarescircuit.jabbah.draw.style.BasicStyle(
				color = io.antarescircuit.jabbah.draw.graphics.CompositeColor(fg, bg ?: fg, text ?: fg),
				stroke = stroke,
				font = font,
			)
		// --border-strong, --bg-raised and --text, and --accent of styles/tokens.css
		io.antarescircuit.antares.view.theme.AbstractAntaresLightThemeBuilder.lightTooltipStyle =
			style(color(195, 201, 209), color(255, 255, 255), color(29, 35, 43), thin)
		io.antarescircuit.antares.view.theme.AbstractAntaresLightThemeBuilder.lightFocusStyle = style(color(194, 65, 12), stroke = focus)
		io.antarescircuit.antares.view.theme.DarculaThemeBuilder.tooltipStyle =
			style(color(70, 74, 80), color(43, 45, 49), color(227, 229, 232), thin)
		io.antarescircuit.antares.view.theme.DarculaThemeBuilder.focusStyle = style(color(240, 122, 67), stroke = focus)
	}

	/** ---- Saving */

	private fun scheduleAutosave() {
		autosaveTimer?.let { JsGlobal.clearTimeout(it) }
		autosaveTimer = JsGlobal.setTimeout({
			autosaveTimer = null
			saveNow()
			notifyChanged()
		}, 700)
	}

	/**
	 * Stores the edited circuit in its project without resetting the undo history.
	 * The desktop's explicit save resets the history, which would hurt continuous saving.
	 */
	fun saveNow() = guarded(Unit) {
		autosaveTimer?.let { JsGlobal.clearTimeout(it); autosaveTimer = null }
		val data = dataController.data ?: return@guarded
		val savable = data.savable as? AbstractLibraryItemSavable ?: return@guarded
		if (!savable.editable || modeHolder.currentMode.isExecute() || !(unsaved || editor.commandManager.hasChanges())) return@guarded
		val lib = savable.item.library ?: return@guarded
		saving = true
		try {
			// The desktop recomputes the manual-symbol flag on saving from every command run while the symbol was shown
			// (documentation edits too); the web editor keeps the flag up to date itself
			val manualSymbol = (data.content as? MetaGraph)?.isManualContainer
			BaseModule.eventBus.post(BeforeSaveEvent(savable))
			if (manualSymbol != null) (data.content as? MetaGraph)?.isManualContainer = manualSymbol
			when {
				savable is LibrarySavable && data.content is MetaGraph ->
					lib.libraryService.updateContainerLibraryElement(lib, data.content as MetaGraph, savable.element, doClone = true)
				savable.item is UndoableStateLibraryItem<*> -> {
					// Store a copy, so later edits of the open document don't change the stored item
					@Suppress("UNCHECKED_CAST")
					(savable.item as UndoableStateLibraryItem<Storable>).updateStorable(StorableCloner.clone(data.content))
					lib.libraryService.updateLibraryItem(lib, savable.item)
				}
			}
			unsaved = false
		} finally {
			saving = false
			notifyChanged()
		}
	}

	/** ---- Library / palette */

	/** Returns the component palette (all libraries imported by the open project) as JSON. */
	fun palette(): String = guarded("[]") { library.palette() }

	/** Adds the palette item [key] at the center of the visible area. */
	fun placeAtCenter(key: String) = guarded(Unit) {
		// Without an open circuit there is nothing to place into
		if (!canPlace()) return@guarded
		val view = editor.view
		val center = view.viewToModel(Point2D(view.width / 2, view.height / 2))
		place(key, freeLocationNear(key, center))
	}

	/**
	 * Finds a location near [p] where the component [key] doesn't overlap another one (keeping a margin of two grid
	 * steps), searching outwards in rings, so that repeated clicks lay parts out next to each other.
	 */
	private fun freeLocationNear(key: String, p: Point2D): Point2D {
		val probe = try {
			library.element(key)?.getNewInstance<io.antarescircuit.jabbah.graph.model.GraphElement>()
		} catch (_: Throwable) {
			null
		} ?: return p
		val grid = editor.view.grid.distance
		val occupied = editor.view.drawing.drawables.map { io.antarescircuit.jabbah.base.geom.Rectangle2D(it.boundingBox).expandBy(grid * 2) }
		// Within the uncovered part of the view, so a new part (and its label) isn't hidden under the tool strip
		val area = editor.view.space.area
		val topLeft = editor.view.viewToModel(Point2D(area.minX, area.minY))
		val bottomRight = editor.view.viewToModel(Point2D(area.maxX, area.maxY))
		val visible = io.antarescircuit.jabbah.base.geom.Rectangle2D(topLeft.x, topLeft.y, bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
		val step = grid * 2
		for (ring in 0..MAX_PLACEMENT_RINGS) {
			for (dy in -ring..ring) {
				for (dx in -ring..ring) {
					if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != ring) continue
					probe.location = snap(p.add(dx * step, dy * step))
					val box = probe.boundingBox
					if (occupied.none { it.intersects(box) } && visible.contains(io.antarescircuit.jabbah.base.geom.Rectangle2D(box).expandBy(grid * 2))) return probe.location
				}
			}
		}
		return p
	}

	private fun canPlace(): Boolean =
		dataController.data != null && !isSymbolView && editView.editable && navigationStack.size <= 1 && !modeHolder.currentMode.isExecute()

	private fun place(key: String, location: Point2D) {
		if (!canPlace()) return
		val element = library.element(key) ?: return
		library.checkPlaceable(element, editor)?.let {
			onMessage("info", "", it)
			return
		}
		activateMainView()
		GraphViewModule.graphViewAppService.addGraphElementViewFromLibrary(
			element, snap(location), io.antarescircuit.jabbah.base.geom.Rotation.R0, editor
		)
		mainCanvas?.requestViewFocus()
	}

	private fun snap(p: Point2D): Point2D {
		val result = SnapResult()
		editor.view.grid.snap(p.x, p.y, result)
		return p.add(result.dx, result.dy)
	}

	private val thumbnails by lazy { WebThumbnails() }

	/**
	 * Renders a preview image of palette item [key] in the current theme and returns it as PNG data URL,
	 * or an empty string if it cannot be rendered.
	 */
	fun thumbnail(key: String, width: Int, height: Int, pixelRatio: Double): Promise<JsString> =
		webStringPromise { resolve, _ -> thumbnailAsync(key, width, height, pixelRatio, resolve) }

	internal fun thumbnailAsync(key: String, width: Int, height: Int, pixelRatio: Double, onDone: (String) -> Unit) {
		val element = guarded(null) { library.element(key) }
		if (element == null) {
			onDone("")
			return
		}
		thumbnails.render(element, width, height, pixelRatio, onDone)
	}

	/** Returns a description and preview availability of the palette item [key] as JSON. */
	fun paletteItemInfo(key: String): String = guarded("null") { library.info(key) }

	/** ---- Properties */

	/** Returns the editable properties of the current selection (or the circuit) as JSON. */
	fun properties(): String = guarded("null") { properties.describe() }

	/** Sets property [key] to [value] (a JSON value) as an undoable command. */
	fun setProperty(key: String, value: String) = guarded(Unit) {
		try {
			properties.set(key, jsonElementToKotlin(parseJson(value)))
		} catch (e: IllegalArgumentException) {
			// A value the property doesn't accept (e.g. an unsupported bit width) is the user's input, not a failure
			onMessage("warning", properties.labelOf(key) ?: "", e.message ?: Translations.getString("base.error.txt"))
		}
		notifyChanged()
	}

	/** ---- Projects */

	/** Lists all projects stored in the browser as JSON. */
	fun projects(): String = guarded("[]") { library.projects() }

	/** Creates a new project with one empty circuit and opens it. Returns the project's UUID. */
	fun createProject(name: String): String = guarded("") {
		saveNow()
		val project = library.createProject(name)
		openProject(project.uuid.id)
		project.uuid.id
	}

	/** Opens project [uuid] with its circuit [circuit] (a UUID), or with its default circuit if [circuit] is empty. */
	fun openProject(uuid: String, circuit: String = "") = guarded(Unit) {
		// Reopening would load a second instance of the open project, detaching the edited circuit from it
		if (LibraryModule.libraryHolder.l?.uuid?.id == uuid) return@guarded
		saveNow()
		if (modeHolder.currentMode.isExecute()) modeHolder.setMode(ApplicationMode.EDIT) {}
		editor.commandManager.reset()
		val id = LibraryIdentification(UUID(uuid), LOCAL_USER)
		if (circuit.isEmpty()) dataController.openProject(id) else dataController.openProject(id, UUID(circuit))
	}

	fun renameProject(uuid: String, name: String) = guarded(Unit) {
		library.renameProject(UUID(uuid), nameFromDisplay(name))
	}

	fun deleteProject(uuid: String) = guarded(Unit) {
		if (LibraryModule.libraryHolder.l?.uuid?.id == uuid) {
			editor.commandManager.reset()
			dataController.closeData()
			LibraryModule.libraryHolder.l = null
		}
		library.deleteProject(UUID(uuid))
	}

	/** Copies project [uuid] (saving it first if it is open) as new project [name]; returns the copy's UUID. */
	fun duplicateProject(uuid: String, name: String): String = guarded("") {
		saveNow()
		library.duplicateProject(UUID(uuid), name)
	}

	/**
	 * Imports a project from exported JSON (see [exportProject]). Returns JSON with the project's `uuid`, or with the
	 * `error` that explains why the file can't be imported.
	 */
	fun importProject(json: String): String = guarded("{}") {
		// Replacing the open project: close it, so that opening it again loads the imported version
		val uuid = (parseJson(json) as? JsonObject)?.get("uuid")?.jsonPrimitive?.contentOrNull
		val replacesOpen = uuid != null && LibraryModule.libraryHolder.l?.uuid?.id == uuid
		if (replacesOpen) {
			saveNow()
			if (modeHolder.currentMode.isExecute()) modeHolder.setMode(ApplicationMode.EDIT) {}
			editor.commandManager.reset()
			dataController.closeData()
			LibraryModule.libraryHolder.l = null
		}
		// After a failed import, the replaced project is open again, as before
		val reopen = {
			if (replacesOpen && ProjectModule.projectDictionaryService.contains(UUID(uuid!!))) {
				dataController.openProject(LibraryIdentification(UUID(uuid), LOCAL_USER))
			}
		}
		try {
			toJson(jObj { "uuid" to library.importProject(json) })
		} catch (e: ImportException) {
			reopen()
			toJson(jObj { "error" to e.message })
		} catch (t: Throwable) {
			runCatching(reopen)
			throw t
		}
	}

	/** Imports the bundled sample project [uuid] as a new, editable project and returns its UUID. */
	fun importSample(uuid: String): String = guarded("") { library.importSample(UUID(uuid)) }

	/**
	 * Exports project [uuid] (open or not) with all its circuits as JSON, with the stored contents of non-volatile parts
	 * if [withData] (for copies kept in the browser, e.g. to undo deleting it).
	 */
	fun exportProject(uuid: String, withData: Boolean = false): String = guarded("") {
		saveNow()
		library.exportProject(UUID(uuid), withData)
	}

	/** ---- Libraries used by the open project */

	/** Lists the system libraries as JSON, with whether the open project imports them. */
	fun libraries(): String = guarded("[]") {
		val project = LibraryModule.libraryHolder.l as? Project
		val direct = project?.importedLibraryIds ?: emptySet()
		val expanded = project?.expandedImports
		toJson(LibraryModule.systemLibraryDictionaryService.getEntries().map { entry ->
			val imported = direct.contains(entry.uuid)
			val indirect = !imported && expanded?.contains(entry.uuid) == true
			val description = RichText.stripToPlainText(entry.description.value ?: "")
			jObj {
				"uuid" to entry.uuid.id
				"name" to entry.name.value
				"description" to description
				"imported" to imported
				"indirect" to indirect
			}
		})
	}

	/** Makes the components of system library [uuid] available in the open project. */
	fun addLibrary(uuid: String) = guarded(Unit) {
		val project = LibraryModule.libraryHolder.l as? Project ?: return@guarded
		project.libraryService.addImport(project, UUID(uuid))
	}

	/** Removes system library [uuid] from the open project, unless circuits still use its components. */
	fun removeLibrary(uuid: String) = guarded(Unit) {
		ProjectModule.projectManagementService.removeImport(UUID(uuid), emptySet())
	}

	/** ---- Circuits */

	/** Returns all items of the open project (circuits, truth tables, state machines, …) as JSON tree. */
	fun items(): String = guarded("null") {
		library.items(LibraryModule.libraryHolder.l, openItemUuid)
	}

	private val openItemUuid: String?
		get() = (dataController.data?.savable as? AbstractLibraryItemSavable)?.item?.let { WebItemKinds.uuidOf(it) }

	/** Opens the project item [uuid]: a circuit in the editor, other items as documents. */
	fun openItem(uuid: String) = openItem(uuid, keepIssues = false)

	/** Opens an item; [keepIssues] keeps the listed issues, e.g. when following one into the circuit it occurs in. */
	private fun openItem(uuid: String, keepIssues: Boolean) = guarded(Unit) {
		val item = library.item(uuid) ?: return@guarded
		if (openItemUuid == uuid) return@guarded
		saveNow()
		if (modeHolder.currentMode.isExecute()) {
			val running = (dataController.data?.content as? MetaGraph)?.let { displayName(it.name) }
			modeHolder.setMode(ApplicationMode.EDIT) {}
			val text = running?.let { Translations.getString("web.simulation.stoppedOf.msg", it) } ?: Translations.getString("web.simulation.stopped.msg")
			onMessage("info", Translations.getString("web.simulation.stopped.title"), text)
		}
		editor.commandManager.reset()
		// Another item opens with its contents, not with the symbol the previous circuit showed
		if (isSymbolView) frame.viewDesktopAction.execute(actionEvent("circuit"))
		// The issues are those of the open item: loading reports its own again, so they don't pile up on revisits
		if (!keepIssues) analysis.clearIssues()
		when (item) {
			is ContainerLibraryElement -> BaseModule.eventBus.post(OpenContainerLibraryElementRequest(item))
			is UndoableStateLibraryItem<*> -> dataController.openLibraryItem(item, uuid, item.name.value)
			is io.antarescircuit.jabbah.graph.model.image.ImageLibraryElement ->
				BaseModule.eventBus.post(io.antarescircuit.jabbah.graph.model.image.OpenImageLibraryElementRequest(item))
		}
	}

	/**
	 * Opens the open project or user library again with its open item, so that it loads the libraries it imports
	 * anew, e.g. after one of them was imported, replaced or deleted: its parts, palette and documentation then come
	 * from the libraries as they are now. Like opening another project, this ends the undo history.
	 */
	private fun reopen() {
		val open = LibraryModule.libraryHolder.l ?: return
		val item = openItemUuid
		val circuit = (dataController.data?.content as? MetaGraph)?.uuid
			?: open.defaultElementUUID
			?: open.firstLocalItemOrNull { it is ContainerLibraryElement }?.let { (it as ContainerLibraryElement).uuid }
		saveNow()
		if (modeHolder.currentMode.isExecute()) modeHolder.setMode(ApplicationMode.EDIT) {}
		editor.commandManager.reset()
		if (isSymbolView) frame.viewDesktopAction.execute(actionEvent("circuit"))
		dataController.closeData()
		LibraryModule.libraryHolder.l = null
		val id = LibraryIdentification(open.uuid, LOCAL_USER)
		if (open is Project) dataController.openProject(id, circuit) else dataController.openLibrary(id, circuit)
		// A document (truth table, …) opens after its project
		if (item != null && openItemUuid != item) openItem(item, keepIssues = false)
	}

	/** Renames project item [uuid]. */
	fun renameItem(uuid: String, displayedName: String) = guarded(Unit) {
		val name = nameFromDisplay(displayedName)
		val item = library.item(uuid) ?: return@guarded
		if (item is ContainerLibraryElement) {
			renameCircuit(uuid, name)
			return@guarded
		}
		val lib = item.library ?: return@guarded
		saveNow()
		item.name = Name(TranslatableText(name))
		// The open document is a copy of the item's content; rename it too, so autosave keeps the new name
		if (openItemUuid == uuid) (dataController.data?.content as? io.antarescircuit.jabbah.edit.model.text.description.Namable)?.name = Name(TranslatableText(name))
		lib.libraryService.updateLibraryItem(lib, item)
	}

	/** Deletes project item [uuid], closing it if it is open. */
	/**
	 * The names of the circuits in the open project that use the circuit [uuid] as a sub-circuit, as JSON array.
	 * Deleting it leaves broken references there.
	 */
	fun itemUsages(uuid: String): String = guarded("[]") {
		val lib = LibraryModule.libraryHolder.l ?: return@guarded "[]"
		val target = io.antarescircuit.jabbah.base.UUID(uuid)
		val users = lib.metaGraphIds.filter { it != target }.mapNotNull { id ->
			val metaGraph = lib.getMetaGraph(id)
			val uses = metaGraph.graph.model?.elements?.any {
				it is io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef && it.graphUUID == target
			} ?: false
			if (uses) displayName(metaGraph.name) else null
		}
		toJson(jArrStr(users.sorted()))
	}

	fun deleteItem(uuid: String) = guarded(Unit) {
		val item = library.item(uuid) ?: return@guarded
		val lib = item.library ?: return@guarded
		val isOpen = openItemUuid == uuid
		BaseModule.eventBus.postTwoPhase(
			DeleteLibraryItemRequest(item),
			thenHandler = {
				if (isOpen) {
					editor.commandManager.reset()
					dataController.closeData()
				}
				lib.libraryService.removeLibraryItem(lib, item)
				// Its non-volatile parts' contents go with it (undoing the deletion brings them back from the backup)
				if (item is ContainerLibraryElement) io.antarescircuit.jabbah.graph.model.module.GraphModelModule.nonVolatileService.delete(item.uuid)
			},
			elseHandler = { e -> onMessage("info", "", e.message ?: "") }
		)
	}

	/** Creates a new circuit in the open project and opens it. [type] is "digital" or "analog". */
	fun createCircuit(name: String, type: String) = guarded(Unit) {
		val project = LibraryModule.libraryHolder.l ?: return@guarded
		val graphType: GraphType = if (type == "analog") AntaresGraphTypes.Analog else AntaresGraphTypes.Digital
		MetaGraph.validateName(TranslatableText(name))
		saveNow()
		val metaGraph = MetaGraph.create(TranslatableText(name), graphType)
		if (graphType == AntaresGraphTypes.Analog) useAnalogComponents(project)
		val element = project.libraryService.addContainerLibraryElement(project, metaGraph, project)
		openItem(element.uuid.id)
	}

	fun renameCircuit(uuid: String, name: String) = guarded(Unit) {
		val element = LibraryModule.libraryHolder.getContainerLibraryElement(UUID(uuid)) ?: return@guarded
		MetaGraph.validateName(TranslatableText(name))
		val open = dataController.data?.takeIf { (it.content as? MetaGraph)?.uuid == element.uuid }
		if (open != null && open.savable.editable && !modeHolder.currentMode.isExecute()) {
			// The open circuit: an undoable edit like the inspector's Name, so undoing earlier edits can't revert the
			// name behind the user's back. Saving stores the name in the project
			val model = { (open.content as MetaGraph).graph.model!! }
			editor.commandManager.execute(WebValueCommand("edit.property.name.name", { model().name }, { model().name = it }, Name(TranslatableText(name))))
			unsaved = true
			saveNow()
			return@guarded
		}
		saveNow()
		element.library!!.libraryService.renameContainerLibraryElement(element, TranslatableText(name))
		(dataController.data?.content as? MetaGraph)?.let {
			if (it.uuid == element.uuid) it.graph.model?.name = Name(TranslatableText(name))
		}
	}

	fun duplicateCircuit(uuid: String) = guarded(Unit) {
		val element = LibraryModule.libraryHolder.getContainerLibraryElement(UUID(uuid)) ?: return@guarded
		val lib = element.library!!
		saveNow()
		val copy = lib.libraryService.duplicateContainerLibraryElement(
			lib.libraryService.getDirectoryOf(lib, element),
			element,
			TranslatableText(Translations.getString("library.action.duplicateGraph.newName", element.name.value))
		)
		openItem(copy.uuid.id)
	}

	/** ---- Earlier versions of circuits (the web app keeps them, see `history.ts`) */

	/** Reads a stored circuit file, or returns `null` if [xml] is not a version of circuit [uuid]. */
	private fun readVersion(uuid: String, xml: String): MetaGraph? =
		(StoreXmlReader(io.antarescircuit.jabbah.io.TreeXmlReader(xml)).readStorable() as? MetaGraph)?.takeIf { it.uuid.id == uuid }

	/** Draws [xml], a stored version of circuit [uuid], as SVG in the current theme ("" if it can't be read). */
	fun previewVersion(uuid: String, xml: String): String = guarded("") {
		val graphView = readVersion(uuid, xml)?.graph?.graphView ?: return@guarded ""
		val drawables = graphView.drawables.filter { it.visible }
		if (drawables.isEmpty()) return@guarded ""
		val box = io.antarescircuit.jabbah.base.geom.Rectangle2D(drawables.first().boundingBox)
		drawables.forEach { box.add(it.boundingBox) }
		val g = io.antarescircuit.jabbah.draw.graphics.SvgGraphics2D()
		graphView.drawStandalone(io.antarescircuit.jabbah.draw.module.DrawModule.drawContextFactory(g, null, editor.view.applicationContext))
		val inset = 20.0
		g.toSvg(box.x - inset, box.y - inset, box.width + 2 * inset, box.height + 2 * inset, null)
	}

	/**
	 * Replaces circuit [uuid] of the open project or library by [xml], an earlier version of it, keeping the circuit's
	 * current name. An open circuit is opened again, which starts its undo history anew. A deleted circuit is added
	 * again and opened. Returns false if [xml] is not a version of this circuit or the circuit can't be changed.
	 */
	fun restoreVersion(uuid: String, xml: String): Boolean = guarded(false) {
		val metaGraph = readVersion(uuid, xml) ?: return@guarded false
		val project = LibraryModule.libraryHolder.l ?: return@guarded false
		val element = LibraryModule.libraryHolder.getContainerLibraryElement(UUID(uuid))
		if (element == null) {
			saveNow()
			MetaGraph.validateName(metaGraph.translatableName)
			project.libraryService.addContainerLibraryElement(project, metaGraph, project)
			openItem(uuid)
			return@guarded true
		}
		val lib = element.library?.takeIf { it === project } ?: return@guarded false
		metaGraph.graph.model?.name = Name(element.name.translation)
		val isOpen = openItemUuid == uuid
		saveNow()
		if (modeHolder.currentMode.isExecute()) modeHolder.setMode(ApplicationMode.EDIT) {}
		if (isOpen) {
			editor.commandManager.reset()
			dataController.closeData()
		}
		lib.libraryService.updateContainerLibraryElement(lib, metaGraph, element, doClone = true)
		if (isOpen) openItem(uuid)
		true
	}

	fun setDefaultCircuit(uuid: String) = guarded(Unit) {
		// Projects and user libraries both open their default circuit first
		val project = LibraryModule.libraryHolder.l ?: return@guarded
		project.libraryService.setDefaultElement(project, UUID(uuid))
	}

	/** ---- Preferences */

	/** Sets how wires are drawn: "autoLayout" (drag from pin to pin) or "setPoints" (click pins and waypoints). */
	fun setConnectMethod(method: String) = guarded(Unit) {
		val connectMethod = io.antarescircuit.jabbah.graph.view.connect.ConnectMethod.withName(method)
		BaseModule.properties.set(io.antarescircuit.jabbah.graph.view.connect.ConnectMethod.PROP_CONNECT_METHOD, connectMethod.customName)
		io.antarescircuit.jabbah.graph.view.connect.CurrentConnectMethod.defaultMethod = connectMethod
	}

	/** The display preferences with their current values (see [WebDisplayPreferences]). */
	fun displayPreferences(): String = WebDisplayPreferences.describe()

	/** ---- Appearance */

	fun setDark(dark: Boolean) = guarded(Unit) {
		Themes.store(if (dark) DARK_THEME else LIGHT_THEME)
		AntaresThemes.install()
		mainCanvas?.let { it.backgroundColor = io.antarescircuit.jabbah.draw.style.DrawStyleModule.styleProvider.getStyle(io.antarescircuit.jabbah.draw.style.StyleType.BACKGROUND).color.backgroundColor; it.repaint() }
		containerCanvas?.let { it.backgroundColor = io.antarescircuit.jabbah.draw.style.DrawStyleModule.styleProvider.getStyle(io.antarescircuit.jabbah.draw.style.StyleType.BACKGROUND).color.backgroundColor; it.repaint() }
		editor.view.repaint()
	}
}

/** An [EventBus] that reports every posted event, so the web application can refresh after any change. */
private class NotifyingEventBus(
	private val delegate: EventBus,
	private val listener: (Any) -> Unit,
) : EventBus by delegate {
	override fun post(event: Any) {
		delegate.post(event)
		listener(event)
	}
}
