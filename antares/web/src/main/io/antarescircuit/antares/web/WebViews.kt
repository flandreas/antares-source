package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.app.ApplicationDataView
import io.antarescircuit.jabbah.app.ModalMessageType
import io.antarescircuit.jabbah.app.Savable
import io.antarescircuit.jabbah.app.SaveUnchangedDataDecision
import io.antarescircuit.jabbah.draw.View
import io.antarescircuit.jabbah.draw.graphics.CompositeColor
import io.antarescircuit.jabbah.draw.view.ContentViewManager
import io.antarescircuit.jabbah.edit.DrawingView
import io.antarescircuit.jabbah.edit.DrawingViewContent
import io.antarescircuit.jabbah.edit.EditInputEventContext
import io.antarescircuit.jabbah.edit.properties.ComponentPropertyPanel
import io.antarescircuit.jabbah.execution.issue.IssuesView
import io.antarescircuit.jabbah.graph.ui.GraphEditView
import io.antarescircuit.jabbah.graph.ui.GraphFrame
import io.antarescircuit.jabbah.graph.ui.GraphFrameController
import io.antarescircuit.jabbah.graph.ui.GraphNavigationView
import io.antarescircuit.jabbah.graph.ui.NavigationStackEntry
import io.antarescircuit.jabbah.graph.ui.NavigationStackView
import io.antarescircuit.jabbah.graph.ui.NavigationStackViewController
import io.antarescircuit.jabbah.graph.ui.container.ContainerPanelView
import io.antarescircuit.jabbah.graph.ui.container.SymbolComparatorView
import io.antarescircuit.jabbah.graph.ui.scenario.ScenarioPropertyPanel
import io.antarescircuit.jabbah.graph.ui.usecase.UsecasePropertyPanel
import io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopView
import io.antarescircuit.jabbah.graph.ui.desktop.GraphDesktopViewItem
import io.antarescircuit.jabbah.graph.ui.documentation.DocumentationPanelController
import io.antarescircuit.jabbah.graph.ui.documentation.DocumentationPanelView
import io.antarescircuit.jabbah.graph.ui.graphpanel.GraphPanelView
import io.antarescircuit.jabbah.graph.ui.graphpanel.IssuesSummary
import io.antarescircuit.jabbah.graph.ui.hierarchy.GraphHierarchyView
import io.antarescircuit.jabbah.graph.ui.library.LibraryPanelView
import io.antarescircuit.jabbah.graph.ui.library.LibraryTreePanel
import io.antarescircuit.jabbah.graph.ui.library.LibraryTreeView
import io.antarescircuit.jabbah.graph.ui.logview.LogView
import io.antarescircuit.jabbah.graph.library.ContainerLibraryElement
import io.antarescircuit.jabbah.graph.library.Library
import io.antarescircuit.jabbah.graph.library.LibraryFilter
import io.antarescircuit.jabbah.graph.library.LibraryImportsEvent
import io.antarescircuit.jabbah.graph.library.LibraryItemAddedEvent
import io.antarescircuit.jabbah.graph.library.LibraryItemMovedEvent
import io.antarescircuit.jabbah.graph.library.LibraryItemRemovedEvent
import io.antarescircuit.jabbah.graph.library.LibraryItemUpdatedEvent
import io.antarescircuit.jabbah.graph.library.LibraryRenamedEvent
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import io.antarescircuit.jabbah.graph.library.LibraryDirectory
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.io.Storable

/*
 * Browser implementations of the views required by the shared UI controllers.
 * The actual UI is rendered by the web application, so most views only notify it about changes.
 */

/** Signals the web application that the editor state changed and should be re-read. */
internal typealias Notify = () -> Unit

internal class WebApplicationDataView(
	private val notify: Notify,
	private val message: (type: String, title: String, text: String) -> Unit,
) : ApplicationDataView {
	override fun dispose() {}

	/** Changes are always kept: the web editor saves automatically. */
	override fun decideSaveChangedData(action: String) = SaveUnchangedDataDecision.Yes

	override fun defineSavableForStoring(storable: Storable, currentSavable: Savable?): Savable? = currentSavable

	override fun defineSavableForLoading(): Savable? = null

	override fun showModalMessage(type: ModalMessageType, title: String, message: String) {
		message(type.name.lowercase(), title, message)
		notify()
	}

	override fun registerKeepAliveUsage() {}
}

/**
 * The single navigation view of the main editor, also acting as its edit view and navigation stack view.
 */
internal class WebGraphEditView(
	private val controllerProvider: () -> NavigationStackViewController,
	private val drawingViewProvider: () -> DrawingView<GraphElementView<*>, GraphView>,
	private val notify: Notify,
) : GraphEditView, GraphNavigationView, NavigationStackView {

	override fun dispose() {}

	/** ---- [GraphEditView] */
	override val graphNavigationView: GraphNavigationView get() = this

	/** ---- [GraphNavigationView] / [GraphDesktopViewItem] */
	override val layoutWidth: Int get() = drawingView.width
	override val layoutHeight: Int get() = drawingView.height
	override val graphView: GraphView get() = drawingView.drawing
	override val reusable: Boolean get() = true
	override val showsNavigationRoot: Boolean get() = controller.navigationStack.size <= 1
	override fun refresh() = notify()
	override val drawingView: DrawingView<GraphElementView<*>, GraphView> get() = drawingViewProvider()
	override var contextColor: CompositeColor? = null
	override val isDetached: Boolean = false
	override fun disposeItem() {}
	override fun findContent(condition: (DrawingViewContent<GraphElementView<*>, GraphView>) -> Boolean): DrawingViewContent<*, *>? = null
	override fun createCloseRequest(): Any = "Close Request"
	override fun displays(content: Any?): Boolean = content === graphView
	override val mainUI: Any? get() = null
	override val view: View<out EditInputEventContext> get() = drawingView

	/** ---- [NavigationStackView] */
	override val controller: NavigationStackViewController get() = controllerProvider()
	override var editable: Boolean = false
		set(value) {
			field = value
			notify()
		}
	override var active: Boolean = false
}

internal class WebGraphPanelView(
	override val graphEditView: GraphEditView,
	private val notify: Notify,
) : GraphPanelView {
	override var issuesSummary: IssuesSummary? = null
		set(value) {
			field = value
			notify()
		}

	override fun updateDynamicToolbar() = notify()
	override fun dispose() {}
}

internal class WebGraphFrame(
	private val controller: () -> GraphFrameController<*>,
	private val onDisplayedViewChanged: () -> Unit,
) : GraphFrame {
	override val applicationMode get() = controller().applicationModeHolder.currentMode
	override val desktopView: View<*> get() = controller().editor.view
	override val containerView: View<*> get() = controller().containerPanelController.drawingView
	override val desktopViewShowsNavigationRoot: Boolean get() = true
	override fun notifyDisplayedView() = onDisplayedViewChanged()
	override fun dispose() {}
}

/**
 * Reports which item is shown in the main area (the circuit editor or a [WebDocumentItem])
 * and which item is opened additionally, e.g. memory contents, to the web editor.
 */
internal class WebGraphDesktopView(
	private val onMainItem: (GraphDesktopViewItem?) -> Unit,
	private val onChildItem: (GraphDesktopViewItem?) -> Unit,
	private val createSideView: (SubGraphVerticeView<*>, CompositeColor?, Boolean) -> GraphDesktopViewItem,
	private val onSideViewsChanged: (shown: GraphDesktopViewItem?, closed: GraphDesktopViewItem?) -> Unit,
) : GraphDesktopView {
	override fun createSubGraphDesktopItem(
		verticeView: SubGraphVerticeView<*>,
		referenceColor: CompositeColor?,
		isParentDetached: Boolean,
		viewManager: ContentViewManager
	): GraphDesktopViewItem = createSideView(verticeView, referenceColor, isParentDetached)

	override fun showMainItem(item: GraphDesktopViewItem) = onMainItem(item)

	override fun showChildItem(item: GraphDesktopViewItem) =
		if (item is WebSideView) onSideViewsChanged(item, null) else onChildItem(item)

	override fun closeChildItem(item: GraphDesktopViewItem) =
		if (item is WebSideView) onSideViewsChanged(null, item) else onChildItem(null)

	override fun closeAll() {
		onSideViewsChanged(null, null)
		onChildItem(null)
		onMainItem(null)
	}
	override fun dispose() {}
}

/**
 * The symbol panel of [controller]. Like the desktop's `ContainerTree`, it lays out a generated (not manually edited)
 * symbol again when the circuit's inputs and outputs or its name change, so that the symbol always shows their pins.
 */
internal class WebContainerPanelView(
	private val notify: Notify,
	private val controller: () -> io.antarescircuit.jabbah.graph.ui.container.ContainerPanelController?,
	/** The data of the circuit whose symbol is shown, for its stored "manual symbol" flag. */
	private val data: () -> io.antarescircuit.jabbah.app.ApplicationDataViewController? = { null },
	/** Marks the circuit as changed, so that a symbol completed on opening is saved with the next autosave. */
	private val markChanged: () -> Unit = {},
	private val eventBus: io.antarescircuit.jabbah.base.event.EventBus = io.antarescircuit.jabbah.base.module.BaseModule.eventBus,
) : ContainerPanelView {
	private var isManualContainer = false

	/**
	 * The symbol is generated, not edited by hand. Besides the controller's flag (which follows the undo history and
	 * can be reset by replaying it), the stored flag of the circuit counts, so that a saved manual symbol is never
	 * regenerated. Like the desktop, generated symbols are laid out right away, also while undo replays the history
	 * (which re-creates the circuit's ports, but not the symbol's pins).
	 */
	private val requiresAutoLayout: Boolean
		get() = !isManualContainer && !storedManual &&
			io.antarescircuit.jabbah.graph.container.CurrentContainerDrawingLayouter.value.doesLayout

	/** Edited by hand: stored so, or edited in the symbol editor since the circuit was opened. */
	private val storedManual: Boolean
		get() = (data()?.data?.content as? io.antarescircuit.jabbah.graph.MetaGraph)?.isManualContainer == true ||
			controller()?.editor?.commandManager?.let { io.antarescircuit.jabbah.graph.container.isManualContainer(false, it) } == true

	private val portViewHandler: io.antarescircuit.jabbah.base.event.EventHandler<io.antarescircuit.jabbah.graph.view.editor.GraphPortViewEvent> = {
		if (requiresAutoLayout) generateContainerDrawing()
		else if (it.type == io.antarescircuit.jabbah.graph.view.editor.GraphPortViewEvent.Type.ADD) addMissingPins(it.graphPortView)
	}
	private val portNameHandler: io.antarescircuit.jabbah.base.event.EventHandler<io.antarescircuit.jabbah.graph.model.GraphPortNameChanged<*>> = {
		if (requiresAutoLayout && ownsPort(it.graphPort)) generateContainerDrawing()
	}
	private val portTypeHandler: io.antarescircuit.jabbah.base.event.EventHandler<io.antarescircuit.jabbah.graph.model.GraphPortTypeChanged<*>> = {
		if (requiresAutoLayout && ownsPort(it.graphPort)) generateContainerDrawing()
	}
	private val nameHandler: io.antarescircuit.jabbah.base.event.EventHandler<io.antarescircuit.jabbah.edit.model.text.description.NameChangedEvent> = {
		if (requiresAutoLayout && it.owner === controller()?.graphView?.graph) generateContainerDrawing()
	}

	init {
		eventBus.register(io.antarescircuit.jabbah.graph.view.editor.GraphPortViewEvent::class, portViewHandler)
		eventBus.register(io.antarescircuit.jabbah.graph.model.GraphPortNameChanged::class, portNameHandler)
		eventBus.register(io.antarescircuit.jabbah.graph.model.GraphPortTypeChanged::class, portTypeHandler)
		eventBus.register(io.antarescircuit.jabbah.edit.model.text.description.NameChangedEvent::class, nameHandler)
	}

	private fun ownsPort(port: Any): Boolean = controller()?.graphView?.graph?.graphPorts?.contains(port) == true

	override val rightSidebarOpen: Boolean = false
	override fun dataChanged() {
		// Generated symbols saved without some of their pins (e.g. by earlier versions of the web editor) get them now
		val c = controller()
		val drawing = c?.containerDrawing
		val ports = c?.graphView?.graph?.graphPorts
		val missingPins = { drawing != null && ports != null && ports.any { port -> port.name.let { it != null && drawing.getPortViewComponent(it) == null } } }
		// Hand-edited symbols are left as they are here, as they may leave out a port on purpose
		if (requiresAutoLayout && missingPins()) {
			generateContainerDrawing()
			// Saved with the next autosave (keeping the undo history), if the pins could be added
			if (c?.editable == true && !missingPins()) markChanged()
		}
		notify()
	}
	override fun updateIsManualContainer(isManualContainer: Boolean) {
		this.isManualContainer = isManualContainer
		notify()
	}
	override fun confirmGenerateContainerDrawing(title: String): Boolean = true
	override fun generateContainerDrawing() {
		val c = controller() ?: return
		val graphView = c.graphView ?: return
		val drawing = c.containerDrawing ?: return
		io.antarescircuit.jabbah.graph.container.CurrentContainerDrawingLayouter.value.layout(graphView, drawing, addLabel = true)
		notify()
	}
	/**
	 * Gives an input or output [added] to the circuit a pin on its hand-edited symbol, below the pins of its side, and
	 * leaves the rest of the symbol as it is. The desktop lists such ports in its symbol tree to be placed by hand; the web
	 * editor has no such tree, so without this they couldn't be connected (e.g. after deleting and undoing them).
	 */
	private fun addMissingPins(added: io.antarescircuit.jabbah.graph.view.GraphPortView<*>) {
		val c = controller() ?: return
		val graphView = c.graphView ?: return
		val drawing = c.containerDrawing ?: return
		val graph = graphView.graph ?: return
		val missing = listOf(added).filter { v -> graphView.getGraphPortViews().contains(v) && v.model.name.let { it != null && drawing.getPortViewComponent(it) == null } }
		if (missing.isEmpty()) return
		val pins = drawing.drawables.filterIsInstance<io.antarescircuit.jabbah.graph.container.PortViewComponent>()
		val box = drawing.drawables.filter { it !is io.antarescircuit.jabbah.graph.container.OriginIndicator }
			.map { it.boundingBox }.reduceOrNull { a, b -> io.antarescircuit.jabbah.base.geom.Rectangle2D(a).add(b) }
		var nextId = (pins.maxOfOrNull { it.port.portId } ?: 0) + 1
		val dist = io.antarescircuit.jabbah.graph.container.AbstractContainerDrawingFiller.PIN_DIST.toDouble()
		for (input in listOf(true, false)) {
			val side = pins.filter { it.port.portType.isInput == input }
			val x = side.firstOrNull()?.location?.x ?: (if (input) box?.minX else box?.maxX) ?: 0.0
			var y = side.maxOfOrNull { it.location.y }?.plus(dist) ?: box?.minY ?: 0.0
			for (portView in missing.filter { it.model.portType.isInput == input }) {
				val port = io.antarescircuit.jabbah.graph.model.module.GraphModelModule.portFactory.createSubGraphPort(portView.model, graph.type)
				val view = io.antarescircuit.jabbah.graph.view.module.GraphViewModule.portViewFactory.createPortView(
					port, if (input) io.antarescircuit.jabbah.base.geom.Direction.WEST else io.antarescircuit.jabbah.base.geom.Direction.EAST,
				)
				val pin = io.antarescircuit.jabbah.graph.view.module.GraphViewModule.portViewFactory.createPortViewComponent(view)
				pin.location = io.antarescircuit.jabbah.base.geom.Point2D(x, y)
				drawing.add(pin)
				pin.port.portId = nextId++
				y += dist
			}
		}
		notify()
	}

	override fun activeChanged() = notify()
	override fun dispose() {
		eventBus.unregister(portViewHandler)
		eventBus.unregister(portNameHandler)
		eventBus.unregister(portTypeHandler)
		eventBus.unregister(nameHandler)
	}
}

internal class WebDocumentationPanelView(
	private val controller: DocumentationPanelController,
	private val notify: Notify,
) : DocumentationPanelView {
	/**
	 * The displayed text: follows the model, and is set by the web application before asking the controller
	 * to store edited documentation. The controller writes it into circuits being saved, so it must not lag behind.
	 */
	var text: String = ""
	override val viewText: String get() = text
	override fun notifyModelDataChanged() {
		text = controller.text ?: ""
		notify()
	}
	override fun notifyEditabilityChanged() = notify()
	override fun notifyModeChanged() = notify()
	override fun refreshPreview() {}
	override fun dispose() {}
}

internal class WebLibraryViews(private val notify: Notify) : LibraryPanelView, LibraryTreeView, LibraryTreePanel {
	override fun refresh() = notify()
	override fun dispose() {}

	override fun openMainLibrary(library: Library) = notify()
	override fun closeMainLibrary() = notify()
	override fun reload() = notify()
	override fun expandTo(element: ContainerLibraryElement) {}
	override fun expandFolder(folderName: String) {}
	override fun expandToCurrentSavable() {}
	override fun expandAllFromSelection() {}
	override fun collapseAtSelection() {}

	override fun handle(event: LibraryItemAddedEvent) = notify()
	override fun handle(event: LibraryItemRemovedEvent) = notify()
	override fun handle(event: LibraryItemUpdatedEvent) = notify()
	override fun handle(event: LibraryItemMovedEvent) = notify()
	override fun handle(event: LibraryRenamedEvent) = notify()

	override val folderOfSelectedItem: LibraryDirectory? get() = null

	override fun filter(filter: LibraryFilter?) {}
	override fun clearFilter() {}
}

/** Collects all remaining views that only need to notify the web application. */
internal class WebPassiveViews(private val notify: Notify) :
	ComponentPropertyPanel, ScenarioPropertyPanel, UsecasePropertyPanel, SymbolComparatorView,
	IssuesView, LogView, GraphHierarchyView {
	override fun dispose() {}
	override fun reset() {}
	override fun handleBeanReplaced() = notify()
	override fun refresh() = notify()
	override fun notifyNewIssues() = notify()
	override fun showCannotOpenMessage() {}
	override fun refresh(oldColumnsCount: Int) {}
	override fun handleRemove(subGraphVerticeView: SubGraphVerticeView<*>) {}
}

internal fun rootEntryFor(view: GraphNavigationView) = NavigationStackEntry(content = view.drawingView!!.content)
