package io.antarescircuit.antares.web

import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.view.net.tunnel.TunnelFlowDirection
import io.antarescircuit.antares.view.net.tunnel.TunnelView
import io.antarescircuit.jabbah.base.Issue
import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.IssueSeverity
import io.antarescircuit.jabbah.base.JsExportable
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.richtext.RichText
import io.antarescircuit.jabbah.draw.graphics.FontImpl
import io.antarescircuit.jabbah.draw.view.FocusDrawablePlayer
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.OpenContainerLibraryElementRequest
import io.antarescircuit.jabbah.graph.model.Vertice
import io.antarescircuit.jabbah.graph.model.element.GraphElementCollector
import io.antarescircuit.jabbah.graph.model.element.GraphElementCollectorResultEntry
import io.antarescircuit.jabbah.graph.model.graph.GraphPropagationDelayCalculator
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.ui.NavigationStackEntry
import io.antarescircuit.jabbah.graph.ui.logview.LogView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.connect.unconnected.FindUnconnectedPortsService
import io.antarescircuit.jabbah.graph.view.connect.unconnected.FindUnconnectedPortsType
import io.antarescircuit.jabbah.graph.view.connect.unconnected.UnconnectedElement
import io.antarescircuit.jabbah.graph.view.connect.unconnected.UnconnectedKind
import io.antarescircuit.jabbah.base.util.JsGlobal
import io.antarescircuit.jabbah.graph.view.vertice.OpenHierarchySubGraphRequest
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.draw.ZoomStrategy
import io.antarescircuit.jabbah.draw.ViewTransformation
import io.antarescircuit.jabbah.draw.view.ZoomedPointTranslation
import kotlinx.serialization.json.JsonArray

/**
 * Analysis and navigation views of the desktop's graph panel: unconnected ports (`FindUnconnectedPortsAction`),
 * issues (`IssuesViewSwing`), the log of probes (`LogViewSwing`), circuit statistics (`GraphStatistics`),
 * the propagation delay (`CalculatePropagationDelayAction`), global tunnels (`GlobalTunnelPanel`) and the
 * sub-circuit hierarchy (`GraphHierarchyViewSwing`).
 */
@JsExportable
class WebAnalysis internal constructor(private val ctx: WebEditorContext) {

	private companion object {
		const val MAX_LOG_ROWS = 1000

		/** How long after the last edit the circuit is checked again (see [scheduleCheck]). */
		const val CHECK_DELAY = 300

		/** How many pins of one bit width an issue about inconsistent bit widths names. */
		const val MAX_LISTED_PINS = 4
	}

	private val panel get() = ctx.frame().graphPanelViewController
	private val navigation get() = panel.editViewController.graphNavigationViewController
	private val metaGraph get() = ctx.dataController().data?.content as? MetaGraph

	init {
		// The passive default view ignores log changes, which arrive outside of editor events
		panel.logViewController.view = object : LogView {
			override fun refresh(oldColumnsCount: Int) = ctx.notifyChanged()
			override fun dispose() {}
		}
	}

	/** ---- Unconnected ports */

	/**
	 * Finds unconnected ports in the open circuit ([scope] `circuit`) or in all circuits of the project (`project`);
	 * [type] is `inputs`, `outputs` or `all` (which includes lone tunnels and open wires). Like on the desktop, the
	 * results are posted as issues that show the element when opened. Returns the number of results.
	 */
	fun unconnected(scope: String, type: String): Int = ctx.guarded(0) {
		val findType = FindUnconnectedPortsType.withCustomName(type)
		val library = LibraryModule.libraryHolder.library
		// The library must contain the current state of the open circuit
		ctx.saveNow()
		val results = if (scope == "project") {
			FindUnconnectedPortsService.findInLibrary(library, findType)
		} else {
			val metaGraph = metaGraph ?: return@guarded 0
			FindUnconnectedPortsService.findInMetaGraph(metaGraph, findType, library)
		}
		issuesController.clearIssues()
		val sorted = results.sortedWith(compareBy({ displayName(it.metaGraphName) }, { it.viewId })).toSet()
		FindUnconnectedPortsService.postAsIssues(sorted, BaseModule.eventBus) { issue ->
			(issue.data as? UnconnectedElement)?.let { reveal(it.metaGraphId.id, it.viewId) }
		}
		ctx.notifyChanged()
		results.size
	}

	/**
	 * Selects and focuses the component with [viewId] in the circuit [circuit], opening that circuit first if
	 * necessary (desktop: `AbstractFindUnconnectedPortsAction.handleIssue`).
	 */
	fun reveal(circuit: String, viewId: Int) = ctx.guarded(Unit) {
		if (metaGraph?.uuid?.id == circuit) {
			val stack = navigation.navigationStack
			if (stack.size > 1) stack.entry(0)?.let { stack.navigateBackTo(it, quickMode = true) }
			val view = ctx.editor.view
			view.drawing.getWithId(viewId)?.let {
				view.selectionManager.deselectAll()
				view.selectionManager.select(it)
				FocusDrawablePlayer.playFocus(it, view)
			}
		} else {
			LibraryModule.libraryHolder.library.getContainerLibraryElement(UUID(circuit))?.let {
				BaseModule.eventBus.post(OpenContainerLibraryElementRequest(it, viewId))
			}
		}
		ctx.notifyChanged()
	}

	/** ---- Live design checks */

	/** Issues of the open circuit found while editing (see [scheduleCheck]), and the circuit they belong to. */
	private var liveIssues: List<Issue> = emptyList()
	private var liveCircuit: String? = null
	private var checkTimer: Int? = null

	/**
	 * Checks the open circuit for design errors (e.g. inconsistent bit widths, the check that runs when a simulation
	 * starts) and unconnected inputs shortly after the last edit, so that the issues follow the circuit while editing.
	 */
	internal fun scheduleCheck() {
		checkTimer?.let { JsGlobal.clearTimeout(it) }
		checkTimer = JsGlobal.setTimeout({
			checkTimer = null
			ctx.guarded(Unit) { check() }
			ctx.notifyChanged()
		}, CHECK_DELAY)
	}

	private fun check() {
		val metaGraph = metaGraph?.takeIf { ctx.document() == null }
		// While simulating the circuit can't change, and the simulation's own checks ran at its start; but a circuit
		// opened right before the simulation started still needs its first check
		if (ctx.frame().applicationModeHolder.currentMode.isExecute() && liveCircuit == metaGraph?.uuid?.id) return
		val graph = metaGraph?.graph?.model
		if (metaGraph == null || graph == null) {
			liveIssues = emptyList()
			liveCircuit = null
			return
		}
		val circuit = displayName(metaGraph.name)
		val graphView = metaGraph.graph.graphView
		val designErrors = graph.elements.filter { it.designError != null }.map { element ->
			val isNet = element is io.antarescircuit.jabbah.graph.model.Net<*>
			val missing = (element as? SubGraphVerticeRef)?.takeIf { it.isBrokenReference }
			// A missing part is named as far as known (see WebKnownLibraries): its circuit isn't there to tell
			val type = if (missing != null) missingCircuitOf(missing)?.second ?: Translations.getString("web.issue.missingPart.name") else element.type
			IssueImpl(
				IssueSeverity.Error,
				Translations.getString(if (missing != null) "web.issue.missingPart.title" else "graph.designError.name"),
				designErrorDescription(element, graphView),
				if (isNet) Translations.getString("web.issue.wire") else "$type (${element.id})",
				circuit,
				element,
			) { showElement(element) }
		}
		// The oscilloscope's channels are open until the user attaches them to wires, which is no mistake
		val unconnected = FindUnconnectedPortsService.findInMetaGraph(metaGraph, FindUnconnectedPortsType.Inputs)
			.mapNotNull { e -> ((graphView.getWithId(e.viewId) as? VerticeView<*>)?.model ?: return@mapNotNull null) to e }
			.filter { (model, _) ->
				model !is io.antarescircuit.jabbah.graph.model.oscilloscope.Oscilloscope &&
					model !is io.antarescircuit.jabbah.graph.model.oscilloscope.OscilloscopeProbeVertice<*>
			}
			.sortedBy { it.second.viewId }
			.map { (model, e) ->
				val ports = e.portIds.sorted().joinToString(", ") { id -> pinName(model.getPorts().firstOrNull { it.portId == id }, id) }
				val description = Translations.getString(if (e.portIds.size == 1) "web.issue.unconnectedInput" else "web.issue.unconnectedInputs", ports)
				IssueImpl(IssueSeverity.Warning, Translations.getString("web.issue.unconnectedInput.name"), description, e.viewDescription, circuit, e) {
					reveal(e.metaGraphId.id, e.viewId)
				}
			}
		liveIssues = designErrors + unconnected
		liveCircuit = metaGraph.uuid.id
	}

	/** A pin by its name (possibly with markup, see [displayName]), or by its number if it has none. */
	private fun pinName(port: io.antarescircuit.jabbah.graph.model.Port<*>?, id: Int): String =
		port?.name?.takeIf { it.isNotBlank() } ?: id.toString()

	/** Inconsistent bit widths of a wire name the parts and pins of each width, the other errors are described as is. */
	private fun designErrorDescription(element: io.antarescircuit.jabbah.graph.model.GraphElement, graphView: GraphView): String? {
		if ((element as? SubGraphVerticeRef)?.isBrokenReference == true) return missingPartDescription(element)
		val byWidth = (element as? DigitalNet)?.inconsistentBitWidthPorts.orEmpty()
		if (byWidth.isEmpty()) return element.designError?.description
		val widths = byWidth.entries.sortedByDescending { it.key }.joinToString("; ") { (width, ports) ->
			val pins = ports.take(MAX_LISTED_PINS).joinToString(", ") { port ->
				val owner = port.owner
				val view = owner?.let { graphView.getWithModelId(it.id) as? VerticeView<*> }
				val part = if (view != null) "${view.type} ${view.id}" else owner?.type.orEmpty()
				// Unnamed pins are mostly a part's only pin of that width, so the part says enough
				port.name?.takeIf { it.isNotBlank() }?.let { "$part ($it)" } ?: part
			} + if (ports.size > MAX_LISTED_PINS) ", …" else ""
			if (width == 1) Translations.getString("web.issue.bitWidth.one", pins) else Translations.getString("web.issue.bitWidth.other", width, pins)
		}
		return Translations.getString("digitalnet.designError.text", widths)
	}

	/** The library (as far as known) and name of the circuit that the broken reference [ref] uses. */
	private fun missingCircuitOf(ref: SubGraphVerticeRef): Pair<WebKnownLibraries.Known, String>? =
		ref.graphUUID?.let { ctx.library().known.circuit(it.id) }

	/**
	 * Why the part [ref] is missing. Most often a project was shared without the library its parts come from, which is
	 * named if this browser knows it (see [WebKnownLibraries]).
	 */
	private fun missingPartDescription(ref: SubGraphVerticeRef): String {
		val known = ctx.library().known
		val missingLibraries = ctx.project?.expandedImports?.libraries?.filter { it.isBrokenImport }.orEmpty()
		val circuit = missingCircuitOf(ref)
		if (missingLibraries.isEmpty()) {
			val library = circuit?.first?.name
			return if (circuit != null && library != null) Translations.getString("web.issue.missingPart.named", circuit.second, library)
			else Translations.getString("web.issue.missingPart")
		}
		// The part's library, or else the only missing one
		val library = circuit?.first?.takeIf { it.name != null } ?: missingLibraries.singleOrNull()?.let { known.get(it.uuid.id) }
		val name = library?.name ?: return Translations.getString("web.issue.missingLibraryPart")
		return library.file?.let { Translations.getString("web.issue.missingLibraryPart.file", name, it) }
			?: Translations.getString("web.issue.missingLibraryPart.named", name)
	}

	/** Selects the views of [element] in the shown circuit and brings them into view. */
	private fun showElement(element: io.antarescircuit.jabbah.graph.model.GraphElement) {
		val view = ctx.editor.view
		val graphView = view.drawing as? GraphView ?: return
		val views = graphView.getElementViews(element)
		if (views.isEmpty()) return
		view.selectionManager.deselectAll()
		views.forEach { view.selectionManager.select(it) }
		FocusDrawablePlayer.ensureVisible(views, view)
	}

	/**
	 * The listed issues: those of the live check first, then the collected ones (simulation, "Find unconnected
	 * ports"), without the ones the live check covers or that were fixed since: design errors of the open circuit,
	 * and unconnected ports there that are connected now.
	 */
	private fun shownIssues(): List<Issue> {
		// Issues found in circuits that were deleted since can't be shown anymore
		val deleted = issuesController.issueCollector.issues
			.mapNotNullTo(HashSet()) { (it.data as? UnconnectedElement)?.metaGraphId?.id }
			.filterTo(HashSet()) { ctx.library().item(it) == null }
		val collected = issuesController.issueCollector.issues
			.filter { (it.data as? UnconnectedElement)?.metaGraphId?.id !in deleted }
		val open = liveCircuit ?: return collected
		val designError = Translations.getString("graph.designError.name")
		val graphView = ctx.editor.view.drawing as? GraphView
		val kept = collected.filter { issue ->
			when (val data = issue.data) {
				is UUID -> !(data.id == open && issue.name == designError)
				is UnconnectedElement -> data.metaGraphId.id != open || graphView == null || stillUnconnected(data, graphView)
				else -> true
			}
		}
		val reported = kept.mapNotNullTo(HashSet()) { (it.data as? UnconnectedElement)?.takeIf { e -> e.metaGraphId.id == open }?.viewId }
		return liveIssues.filter { (it.data as? UnconnectedElement)?.viewId !in reported } + kept
	}

	private fun stillUnconnected(e: UnconnectedElement, graphView: GraphView): Boolean {
		val view = graphView.getWithId(e.viewId) ?: return false
		return when (e.kind) {
			UnconnectedKind.Port -> (view as? io.antarescircuit.jabbah.graph.view.VerticeView<*>)?.model?.getPorts()
				?.any { it.portId in e.portIds && !it.isConnected } == true
			UnconnectedKind.OpenEdge -> (view as? io.antarescircuit.jabbah.graph.view.EdgeView<*>)?.isFullyConnected == false
			else -> true
		}
	}

	/** The number of listed issues, see [issues]. */
	internal fun issueCount(): Int = shownIssues().size

	/** ---- Issues */

	private val issuesController get() = panel.issuesViewController

	/** The listed issues as JSON array of `{index, severity, name, description, origin, context, canOpen}`. */
	fun issues(): String = ctx.guarded("[]") {
		val error = IssueSeverity.Error
		toJson(shownIssues().mapIndexed { index, issue ->
			val severity = if (issue.severity == error) "error" else "warning"
			val name = displayName(issue.name)
			val description = issue.description?.let { displayName(it) }
			val origin = displayName(issue.origin)
			val context = issue.context?.let { displayName(it) }
			val canOpen = issue.actionHandler != null || circuitOf(issue) != null
			jObj {
				"index" to index
				"severity" to severity
				"name" to name
				"description" to description
				"origin" to origin
				"context" to context
				"canOpen" to canOpen
			}
		})
	}

	/** Shows the origin of the issue at [index], like double-clicking it in the desktop's issues table. */
	fun openIssue(index: Int) = ctx.guarded(Unit) {
		val issue = shownIssues().getOrNull(index) ?: return@guarded
		val handler = issue.actionHandler
		val circuit = if (handler == null) circuitOf(issue) else null
		if (circuit != null) {
			// E.g. a design error in a sub-circuit: open that circuit, where the error is marked. The other issues stay
			// listed, so they can be followed one after another.
			ctx.openItemKeepingIssues(circuit)
		} else if (handler == null) {
			ctx.message("info", Translations.getString("graph.issues.action.open.title"), Translations.getString("graph.issues.action.open.noContent"))
		} else {
			handler(issue)
		}
		ctx.notifyChanged()
	}

	/** The UUID of the project's circuit an issue occurs in, for issues that carry it (e.g. design errors). */
	private fun circuitOf(issue: Issue): String? =
		(issue.data as? UUID)?.id?.takeIf { ctx.library().item(it) != null }

	fun clearIssues() = ctx.guarded(Unit) {
		issuesController.clearIssues()
		ctx.notifyChanged()
	}

	/** ---- Log of probes */

	/** The logged values as JSON `{columns: [name], rows: [{time, values: [value]}], truncated}` (latest rows only). */
	fun log(): String = ctx.guarded("null") {
		val history = panel.logViewController.logEventHistory
		val columns = (0 until history.eventColumnsCount).map { columnName(history.getEventColumnSource(it)) ?: RichText.stripToPlainText(history.getEventColumnName(it)) }
		val first = (history.rowsCount - MAX_LOG_ROWS).coerceAtLeast(0)
		val rows = (first until history.rowsCount).map { row ->
			val time = history.getTime(row).toDouble()
			val values = jArrStr(columns.indices.map { history.getValue(row, it) })
			jObj {
				"time" to time
				"values" to values
			}
		}
		val truncated = first > 0
		toJson(jObj {
			"columns" to jArrStr(columns)
			"rows" to jArr(rows)
			"truncated" to truncated
		})
	}

	/** Names an unnamed probe of the shown circuit like the properties do ("Probe #4"); null for others. */
	private fun columnName(source: Vertice): String? {
		if (!source.name.isNullOrBlank()) return null
		val view = (ctx.editor.view.drawing as? GraphView)?.getWithModelId(source.id)?.takeIf { it.model === source } ?: return null
		return "${Translations.getString("library.element.Probe.name")} #${view.id}"
	}

	fun clearLog() = ctx.guarded(Unit) {
		panel.logViewController.clearAction.execute(ActionEvent(null, this, 0, "clearLog", System.currentTimeMillis()))
		ctx.notifyChanged()
	}

	/** ---- Statistics and propagation delay */

	/**
	 * Counts the components of the displayed (sub-)circuit as JSON `{circuit, immediate, flat, deep}`, each a list of
	 * `{name, count, subCircuit, scripted}` sorted by count (desktop: `GraphStatisticsPanel`).
	 */
	fun statistics(): String = ctx.guarded("null") {
		val graphView = ctx.editor.view.drawing as? GraphView ?: return@guarded "null"
		val graph = graphView.graph ?: return@guarded "null"
		val result = GraphElementCollector(font = FontImpl()).collect(graph)
		val name = displayName(graph.name.getTranslation())
		toJson(jObj {
			"circuit" to name
			"immediate" to entries(result.immediate)
			"flat" to entries(result.flat)
			"deep" to entries(result.deep)
			"nets" to jObj {
				"immediate" to netCount(result.immediate)
				"flat" to netCount(result.flat)
				"deep" to netCount(result.deep)
			}
		})
	}

	/** The collector also counts nets (named "Connection"), which aren't components: they are listed separately. */
	private val netType get() = Translations.getString("graph.styleType.edge.name")

	private fun netCount(entries: Collection<GraphElementCollectorResultEntry>): Int = entries.filter { it.id == netType }.sumOf { it.count }

	private fun entries(entries: Collection<GraphElementCollectorResultEntry>): JsonArray {
		val subGraphClass = SubGraphVerticeRef::class
		return jArr(entries.filter { it.id != netType }
			.sortedWith(compareByDescending<GraphElementCollectorResultEntry> { it.count }.thenBy { it.name })
			.map { e ->
				val name = displayName(e.name)
				val subCircuit = e.clazz == subGraphClass
				jObj {
					"name" to name
					"count" to e.count
					"subCircuit" to subCircuit
					"scripted" to e.isScripted
				}
			})
	}

	/** The longest propagation delay through the open circuit, or -1 if it is undefined (e.g. due to loops). */
	fun propagationDelay(): Double = ctx.guarded(-1.0) {
		val graph = metaGraph?.graph?.model ?: return@guarded -1.0
		GraphPropagationDelayCalculator().calculate(graph).toDouble()
	}

	/** ---- Global tunnels */

	/**
	 * Global tunnels of the project and its imported libraries as JSON array of
	 * `{name, usages: [{circuit, circuitName, inFlow, outFlow, inOut}]}` (desktop: `GlobalTunnelCollector`).
	 */
	fun globalTunnels(): String = ctx.guarded("[]") {
		data class Usage(val circuit: String, val circuitName: String, var inFlow: Boolean = false, var outFlow: Boolean = false, var inOut: Boolean = false)
		val result = mutableMapOf<String, MutableList<Usage>>()
		val flowIn = TunnelFlowDirection.In
		val flowOut = TunnelFlowDirection.Out
		val flowInOut = TunnelFlowDirection.InOut
		// The library must contain the current state of the open circuit
		ctx.saveNow()
		LibraryModule.libraryHolder.library.expandedImports.libraries.forEach { library ->
			library.metaGraphIds.forEach { id ->
				val metaGraph = library.getMetaGraph(id)
				metaGraph.graph.graphView.getDrawables { it is TunnelView && it.isGlobal }
					.map { it as TunnelView }
					.filter { !it.model.name.isNullOrBlank() }
					.forEach { tunnel ->
						val usages = result.getOrPut(tunnel.model.name!!) { mutableListOf() }
						val usage = usages.firstOrNull { it.circuit == metaGraph.uuid.id }
							?: Usage(metaGraph.uuid.id, displayName(metaGraph.name)).also { usages.add(it) }
						usage.inFlow = usage.inFlow || tunnel.flowDirection == flowIn
						usage.outFlow = usage.outFlow || tunnel.flowDirection == flowOut
						usage.inOut = usage.inOut || tunnel.flowDirection == flowInOut
					}
			}
		}
		toJson(result.entries
			.map { (name, usages) -> displayName(name) to usages }
			.sortedBy { it.first.lowercase() }
			.map { (name, usages) ->
				jObj {
					"name" to name
					"usages" to jArr(usages.sortedBy { it.circuitName.lowercase() }.map { u ->
						jObj {
							"circuit" to u.circuit
							"circuitName" to u.circuitName
							"inFlow" to u.inFlow
							"outFlow" to u.outFlow
							"inOut" to u.inOut
						}
					})
				}
			})
	}

	/**
	 * The names a tunnel in the open circuit can connect to, as sorted JSON array: the names of its tunnels and of
	 * the global tunnels in the project's other circuits (not those of libraries, which would all have to be loaded).
	 */
	fun tunnelNames(): String = ctx.guarded("[]") {
		val shown = ctx.editor.view.drawing as? GraphView ?: return@guarded "[]"
		val names = mutableSetOf<String>()
		fun add(view: GraphView, globalOnly: Boolean) = view.getDrawables { it is TunnelView && (!globalOnly || it.isGlobal) }
			.mapNotNull { (it as TunnelView).model.name?.takeIf { name -> name.isNotBlank() } }
			.forEach { names.add(it) }
		add(shown, globalOnly = false)
		val project = ctx.project
		val open = shown.graph?.uuid
		project?.metaGraphIds?.filter { it != open }?.forEach { add(project.getMetaGraph(it).graph.graphView, globalOnly = true) }
		toJson(jArrStr(names.sortedWith(String.CASE_INSENSITIVE_ORDER)))
	}

	/** ---- Sub-circuit hierarchy */

	/** Sub-circuit views of hierarchy nodes by path (IDs of sub-circuit components from the root, joined by "/"). */
	private val hierarchyViews = mutableMapOf<String, GraphView>()
	private var hierarchyRoot: GraphView? = null

	private fun parsePath(path: String): List<Int> = path.split("/").filter { it.isNotEmpty() }.map { it.toInt() }

	/** Returns the graph view at [path] below the circuit's root, creating sub-circuit views like the desktop's tree. */
	private fun hierarchyView(path: List<Int>): GraphView? {
		val root = panel.graphHierarchyController.rootGraphView ?: return null
		if (root !== hierarchyRoot) {
			hierarchyViews.clear()
			hierarchyRoot = root
		}
		var graphView: GraphView = root
		for (i in path.indices) {
			val parent = graphView
			graphView = hierarchyViews.getOrPut(path.take(i + 1).joinToString("/")) {
				val vv = parent.getWithId(path[i]) as? SubGraphVerticeView<*> ?: return null
				if (vv.model.getGraphIfNotBroken() == null) return null
				vv.createSubGraphView(null)
			}
		}
		return graphView
	}

	/**
	 * The sub-circuits inside the hierarchy node at [path] (empty for the root circuit, which also refreshes the
	 * hierarchy) as JSON array of `{path, id, name, circuit, hasChildren}`, or `null` without circuit.
	 */
	fun hierarchy(path: String): String = ctx.guarded("null") {
		if (path.isEmpty()) hierarchyViews.clear()
		val ids = parsePath(path)
		val graphView = hierarchyView(ids) ?: return@guarded "null"
		toJson(graphView.getSubGraphVerticeViews()
			.filter { it.model.getGraphIfNotBroken() != null }
			.sortedBy { displayName(it.describingName).lowercase() }
			.map { vv ->
				val graph = vv.model.getGraphIfNotBroken()!!
				val childPath = (ids + vv.id).joinToString("/")
				val name = displayName(vv.describingName)
				val circuit = displayName(graph.name.getTranslation())
				val hasChildren = graph.script == null && graph.elements.any { it is SubGraphVerticeRef }
				jObj {
					"path" to childPath
					"id" to vv.id
					"name" to name
					"circuit" to circuit
					"hasChildren" to hasChildren
				}
			})
	}

	/** The name of the circuit at the root of the hierarchy, or `null`. */
	fun hierarchyRootName(): String? = ctx.guarded(null) {
		panel.graphHierarchyController.rootGraphView?.graph?.name?.getTranslation()?.let { displayName(it) }
	}

	/** Shows the sub-circuit at [path] in the main view by descending into it level by level. */
	fun navigateHierarchy(path: String) = ctx.guarded(Unit) {
		val stack = navigation.navigationStack
		if (stack.size > 1) stack.entry(0)?.let { stack.navigateBackTo(it, quickMode = true) }
		val drawingView = navigation.drawingView
		val signalHandler = ctx.frame().applicationContextHolder.signalHandlerIfActive
		for (id in parsePath(path)) {
			val vv = drawingView.drawing.getWithId(id) as? SubGraphVerticeView<*> ?: break
			if (vv.model.getGraphIfNotBroken() == null) break
			// Remember zoom and pan of the level being left and where to return to, like GraphNavigationViewController
			stack.peek().content.transformation = ViewTransformation(drawingView.zoomPan, drawingView.transformation.affineTransform.clone())
			stack.peek().voyageOrigin = ZoomedPointTranslation(vv.boundingBox.center, drawingView.modelToView(vv.boundingBox.center), drawingView.zoomFactor)
			stack.push(NavigationStackEntry(subGraphVerticeView = vv, content = drawingView.createContent(vv.createSubGraphView(signalHandler))))
		}
		drawingView.zoomStrategy = ZoomStrategy.FIT_MAX_NORMAL
		ctx.notifyChanged()
	}

	/** Opens the sub-circuit at [path] in a side view, like the desktop hierarchy's "Open" action. */
	fun openHierarchyInSideView(path: String) = ctx.guarded(Unit) {
		val ids = parsePath(path)
		if (ids.isEmpty()) return@guarded
		val parent = hierarchyView(ids.dropLast(1)) ?: return@guarded
		val vv = parent.getWithId(ids.last()) as? SubGraphVerticeView<*> ?: return@guarded
		BaseModule.eventBus.post(OpenHierarchySubGraphRequest(vv, hierarchyRoot ?: return@guarded))
		ctx.notifyChanged()
	}
}
