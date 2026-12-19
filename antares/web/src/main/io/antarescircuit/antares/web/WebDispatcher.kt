package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.draw.view.CanvasSurface
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.js.JsExport

/**
 * Top-level `@JsExport` dispatcher shared identically by Kotlin/JS and Kotlin/WasmJs.
 *
 * WasmJs can only `@JsExport` top-level functions with simple interop types (primitives, strings,
 * `JsAny` external interfaces, and callbacks). Instead of walking Kotlin object properties from JS,
 * `engineHost.ts` invokes methods by dot-separated path (e.g. `"simulation.toggle"`) with a JSON
 * array of arguments.
 *
 * Encoded return wire format (avoids double-encoding large JSON strings):
 * - `"U"` → `undefined` (`Unit`)
 * - `"S" + text` → raw JS `string` (no JSON escaping/parsing)
 * - `"J" + json` → JSON-encoded JS value (`boolean`, `number`, `null`, array)
 */
internal class WebMethodRegistry {

	private val syncMethods = HashMap<String, (JsonArray) -> String>(256)
	private val asyncMethods = HashMap<String, (JsonArray, (String) -> Unit, (String) -> Unit) -> Unit>(8)
	private val canvasMethods = HashMap<String, (JsonArray, CanvasSurface) -> Unit>(8)

	fun unit(path: String, fn: (JsonArray) -> Unit) {
		syncMethods[path] = { args -> fn(args); "U" }
	}

	fun str(path: String, fn: (JsonArray) -> String) {
		syncMethods[path] = { args -> "S" + fn(args) }
	}

	fun optStr(path: String, fn: (JsonArray) -> String?) {
		syncMethods[path] = { args -> fn(args)?.let { "S$it" } ?: "Jnull" }
	}

	fun bool(path: String, fn: (JsonArray) -> Boolean) {
		syncMethods[path] = { args -> if (fn(args)) "Jtrue" else "Jfalse" }
	}

	fun int(path: String, fn: (JsonArray) -> Int) {
		syncMethods[path] = { args -> "J" + fn(args).toString() }
	}

	fun dbl(path: String, fn: (JsonArray) -> Double) {
		syncMethods[path] = { args -> "J" + fn(args).toString() }
	}

	fun intArray(path: String, fn: (JsonArray) -> Array<Int>) {
		syncMethods[path] = { args -> "J" + jArrInt(fn(args).toList()).toString() }
	}

	fun asyncStr(path: String, fn: (JsonArray, (String) -> Unit) -> Unit) {
		asyncMethods[path] = { args, onSuccess, _ -> fn(args) { onSuccess("S$it") } }
	}

	fun asyncOptStr(path: String, fn: (JsonArray, (String?) -> Unit) -> Unit) {
		asyncMethods[path] = { args, onSuccess, _ -> fn(args) { v -> onSuccess(v?.let { "S$it" } ?: "Jnull") } }
	}

	fun canvas(path: String, fn: (JsonArray, CanvasSurface) -> Unit) {
		canvasMethods[path] = fn
	}

	fun callSync(path: String, argsJson: String): String {
		val handler = syncMethods[path] ?: throw IllegalArgumentException("No method $path")
		return handler(parseArgs(argsJson))
	}

	fun callAsync(path: String, argsJson: String, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
		val async = asyncMethods[path]
		if (async != null) {
			try {
				async(parseArgs(argsJson), onSuccess, onError)
			} catch (t: Throwable) {
				onError(t.message ?: t.toString())
			}
			return
		}
		val sync = syncMethods[path]
		if (sync != null) {
			try {
				onSuccess(sync(parseArgs(argsJson)))
			} catch (t: Throwable) {
				onError(t.message ?: t.toString())
			}
			return
		}
		onError("No method $path")
	}

	fun bindCanvas(path: String, argsJson: String, surface: CanvasSurface) {
		val handler = canvasMethods[path] ?: throw IllegalArgumentException("No canvas binding $path")
		handler(parseArgs(argsJson), surface)
	}

	private fun parseArgs(argsJson: String): JsonArray =
		if (argsJson.isEmpty() || argsJson == "[]") EMPTY_ARGS else parseJson(argsJson).jsonArray

	companion object {
		private val EMPTY_ARGS = JsonArray(emptyList())
	}
}

private fun JsonArray.str(i: Int): String = this[i].jsonPrimitive.content
private fun JsonArray.bool(i: Int): Boolean = this[i].jsonPrimitive.boolean
private fun JsonArray.int(i: Int): Int = this[i].jsonPrimitive.int
private fun JsonArray.dbl(i: Int): Double = this[i].jsonPrimitive.double
private fun JsonArray.strArr(i: Int): Array<String> = this[i].jsonArray.map { it.jsonPrimitive.content }.toTypedArray()
private fun JsonArray.intArr(i: Int): Array<Int> = this[i].jsonArray.map { it.jsonPrimitive.int }.toTypedArray()
private fun JsonArray.optBool(i: Int, default: Boolean): Boolean =
	if (i < size && this[i] !is JsonNull) this[i].jsonPrimitive.boolean else default

private object WebEngineHolder {
	var editor: AntaresWebEditor? = null
	var registry: WebMethodRegistry? = null

	fun requireEditor(): AntaresWebEditor = editor ?: error("Antares editor not created")
	fun requireRegistry(): WebMethodRegistry = registry ?: error("Antares editor not created")
}

private fun buildRegistry(e: AntaresWebEditor): WebMethodRegistry = WebMethodRegistry().apply {
	// ---- Top-level editor
	canvas("bindCanvas") { _, s -> e.bindCanvas(s) }
	canvas("bindSymbolCanvas") { _, s -> e.bindSymbolCanvas(s) }
	canvas("bindSideCanvas") { a, s -> e.bindSideCanvas(a.int(0), s) }
	unit("closeSideView") { a -> e.closeSideView(a.int(0)) }
	unit("openInSideView") { e.openInSideView() }
	unit("closeDialog") { e.closeDialog() }
	str("renderStats") { e.renderStats() }
	dbl("simTimeNanos") { e.simTimeNanos() }
	unit("showSymbol") { a -> e.showSymbol(a.bool(0)) }
	str("state") { e.state() }
	bool("perform") { a -> e.perform(a.str(0)) }
	unit("undo") { e.undo() }
	unit("redo") { e.redo() }
	bool("pasteText") { a -> e.pasteText(a.str(0)) }
	unit("zoomIn") { e.zoomIn() }
	unit("zoomOut") { e.zoomOut() }
	unit("zoomAt") { a -> e.zoomAt(a.dbl(0), a.dbl(1), a.dbl(2)) }
	unit("panBy") { a -> e.panBy(a.dbl(0), a.dbl(1)) }
	// Hover tooltips are off while fingers are used: a long press would show them along with the context menu
	unit("setTouchInput") { a ->
		io.antarescircuit.jabbah.base.module.BaseModule.properties.set(io.antarescircuit.jabbah.draw.view.TooltipHandler.PROP_TOOLTIPS_ENABLED, !a.bool(0))
	}
	str("itemUsages") { a -> e.itemUsages(a.str(0)) }
	str("selectionBounds") { e.selectionBounds() }
	str("selectForContextMenu") { a -> e.selectForContextMenu(a.dbl(0), a.dbl(1)) }
	unit("openSubCircuitAt") { a -> e.openSubCircuitAt(a.dbl(0), a.dbl(1), a.bool(2)) }
	unit("openContentsAt") { a -> e.openContentsAt(a.dbl(0), a.dbl(1)) }
	bool("pasteAt") { a -> e.pasteAt(a.dbl(0), a.dbl(1)) }
	unit("zoomToSelection") { e.zoomToSelection() }
	unit("zoomToFit") { e.zoomToFit() }
	unit("zoomToNormal") { e.zoomToNormal() }
	unit("navigateTo") { a -> e.navigateTo(a.int(0)) }
	bool("setSimulating") { a -> e.setSimulating(a.bool(0)) }
	unit("togglePause") { e.togglePause() }
	unit("step") { a -> e.step(if (a.size > 0) a.str(0) else "cycle", if (a.size > 1) a.int(1) else 1) }
	unit("restart") { e.restart() }
	unit("setSpeed") { a -> e.setSpeed(a.int(0)) }
	unit("saveNow") { e.saveNow() }
	str("palette") { e.palette() }
	unit("placeAtCenter") { a -> e.placeAtCenter(a.str(0)) }
	asyncStr("thumbnail") { a, done -> e.thumbnailAsync(a.str(0), a.int(1), a.int(2), a.dbl(3), done) }
	str("paletteItemInfo") { a -> e.paletteItemInfo(a.str(0)) }
	str("properties") { e.properties() }
	unit("setProperty") { a -> e.setProperty(a.str(0), a.str(1)) }
	str("projects") { e.projects() }
	str("createProject") { a -> e.createProject(a.str(0)) }
	unit("openProject") { a -> e.openProject(a.str(0), if (a.size > 1) a.str(1) else "") }
	unit("renameProject") { a -> e.renameProject(a.str(0), a.str(1)) }
	unit("deleteProject") { a -> e.deleteProject(a.str(0)) }
	unit("addMissingSymbolPins") { e.addMissingSymbolPins() }
	unit("resetSymbol") { e.resetSymbol() }
	str("duplicateProject") { a -> e.duplicateProject(a.str(0), a.str(1)) }
	str("importProject") { a -> e.importProject(a.str(0)) }
	str("importSample") { a -> e.importSample(a.str(0)) }
	str("exportProject") { a -> e.exportProject(a.str(0), a.optBool(1, false)) }
	str("libraries") { e.libraries() }
	unit("addLibrary") { a -> e.addLibrary(a.str(0)) }
	unit("removeLibrary") { a -> e.removeLibrary(a.str(0)) }
	str("items") { e.items() }
	unit("openItem") { a -> e.openItem(a.str(0)) }
	unit("renameItem") { a -> e.renameItem(a.str(0), a.str(1)) }
	unit("deleteItem") { a -> e.deleteItem(a.str(0)) }
	unit("createCircuit") { a -> e.createCircuit(a.str(0), a.str(1)) }
	unit("renameCircuit") { a -> e.renameCircuit(a.str(0), a.str(1)) }
	unit("duplicateCircuit") { a -> e.duplicateCircuit(a.str(0)) }
	unit("setDefaultCircuit") { a -> e.setDefaultCircuit(a.str(0)) }
	str("previewVersion") { a -> e.previewVersion(a.str(0), a.str(1)) }
	bool("restoreVersion") { a -> e.restoreVersion(a.str(0), a.str(1)) }
	unit("setConnectMethod") { a -> e.setConnectMethod(a.str(0)) }
	unit("setDark") { a -> e.setDark(a.bool(0)) }
	str("displayPreferences") { e.displayPreferences() }

	// ---- memory
	str("memory.info") { a -> e.memory.info(a.str(0)) }
	str("memory.cells") { a -> e.memory.cells(a.str(0), a.int(1), a.int(2), a.str(3)) }
	str("memory.setValues") { a -> e.memory.setValues(a.str(0), a.int(1), a.strArr(2), a.str(3)) }
	str("memory.fill") { a -> e.memory.fill(a.str(0), a.int(1), a.int(2), a.str(3), a.str(4)) }
	unit("memory.setComment") { a -> e.memory.setComment(a.str(0), a.int(1), a.str(2)) }
	unit("memory.setComments") { a -> e.memory.setComments(a.str(0), a.int(1), a.strArr(2)) }
	unit("memory.clearComments") { a -> e.memory.clearComments(a.str(0), a.int(1), a.int(2)) }
	unit("memory.clear") { a -> e.memory.clear(a.str(0)) }
	unit("memory.undo") { a -> e.memory.undo(a.str(0), a.optBool(1, false)) }
	str("memory.importDump") { a -> e.memory.importDump(a.str(0), a.str(1), a.str(2)) }
	str("memory.exportDump") { a -> e.memory.exportDump(a.str(0), a.str(1)) }
	str("memory.create") { a -> e.memory.create(a.str(0), a.int(1), a.int(2)) }
	unit("memory.setAddressWidth") { a -> e.memory.setAddressWidth(a.int(0)) }
	unit("memory.setDataWidth") { a -> e.memory.setDataWidth(a.int(0)) }
	unit("memory.setName") { a -> e.memory.setName(a.str(0)) }
	bool("memory.canOpenSelected") { e.memory.canOpenSelected() }
	unit("memory.openSelected") { e.memory.openSelected() }

	// ---- truthTables
	unit("truthTables.undo") { e.truthTables.undo() }
	unit("truthTables.redo") { e.truthTables.redo() }
	str("truthTables.notation") { e.truthTables.notation() }
	unit("truthTables.setNotation") { a -> e.truthTables.setNotation(a.str(0), a.bool(1), a.bool(2)) }
	str("truthTables.createTruthTable") { a -> e.truthTables.createTruthTable(a.str(0), a.str(1), a.str(2)) }
	str("truthTables.createExpression") { a -> e.truthTables.createExpression(a.str(0)) }
	str("truthTables.table") { e.truthTables.table() }
	str("truthTables.expressions") { e.truthTables.expressions() }
	str("truthTables.karnaugh") { a -> e.truthTables.karnaugh(a.int(0)) }
	unit("truthTables.setCells") { a -> e.truthTables.setCells(a.str(0)) }
	unit("truthTables.cycleCell") { a -> e.truthTables.cycleCell(a.int(0), a.int(1)) }
	str("truthTables.paste") { a -> e.truthTables.paste(a.int(0), a.int(1), a.str(2)) }
	str("truthTables.restructure") { a -> e.truthTables.restructure(a.str(0), a.str(1)) }
	unit("truthTables.setName") { a -> e.truthTables.setName(a.str(0)) }
	unit("truthTables.setDescription") { a -> e.truthTables.setDescription(a.str(0)) }
	str("truthTables.importCsv") { a -> e.truthTables.importCsv(a.str(0), a.bool(1), a.bool(2)) }
	str("truthTables.exportCsv") { e.truthTables.exportCsv() }
	str("truthTables.expression") { e.truthTables.expression() }
	str("truthTables.checkExpression") { a -> e.truthTables.checkExpression(a.str(0), a.bool(1)) }
	unit("truthTables.setExpressionText") { a -> e.truthTables.setExpressionText(a.str(0)) }
	unit("truthTables.setSingleChar") { a -> e.truthTables.setSingleChar(a.bool(0)) }
	str("truthTables.synthesisTypes") { a -> e.truthTables.synthesisTypes(a.str(0)) }
	str("truthTables.synthesize") { a -> e.truthTables.synthesize(a.str(0), a.str(1), a.str(2), a.bool(3), a.bool(4)) }
	str("truthTables.saveAs") { a -> e.truthTables.saveAs(a.str(0), a.str(1), a.str(2), a.bool(3)) }
	str("truthTables.analyse") { e.truthTables.analyse() }

	// ---- fsm
	str("fsm.create") { a -> e.fsm.create(a.str(0)) }
	canvas("fsm.bindCanvas") { _, s -> e.fsm.bindCanvas(s) }
	unit("fsm.unbind") { e.fsm.unbind() }
	str("fsm.state") { e.fsm.state() }
	unit("fsm.setTool") { a -> e.fsm.setTool(a.str(0)) }
	unit("fsm.setToolLock") { a -> e.fsm.setToolLock(a.bool(0)) }
	unit("fsm.zoomBy") { a -> e.fsm.zoomBy(a.dbl(0)) }
	unit("fsm.zoomToFit") { e.fsm.zoomToFit() }
	unit("fsm.zoomToNormal") { e.fsm.zoomToNormal() }
	str("fsm.properties") { e.fsm.properties() }
	unit("fsm.setProperty") { a -> e.fsm.setProperty(a.str(0), a.str(1)) }
	str("fsm.check") { a -> e.fsm.check(a.str(0), a.str(1)) }
	str("fsm.truthTableError") { e.fsm.truthTableError() }
	str("fsm.createTruthTable") { a -> e.fsm.createTruthTable(a.str(0)) }

	// ---- testcases
	str("testcases.list") { e.testcases.list() }
	int("testcases.add") { a -> e.testcases.add(a.str(0)) }
	int("testcases.duplicate") { a -> e.testcases.duplicate(a.int(0), a.str(1)) }
	unit("testcases.delete") { a -> e.testcases.delete(a.int(0)) }
	unit("testcases.move") { a -> e.testcases.move(a.int(0), a.int(1)) }
	unit("testcases.setProperty") { a -> e.testcases.setProperty(a.int(0), a.str(1), a.str(2)) }
	str("testcases.check") { a -> e.testcases.check(a.int(0), a.str(1)) }
	str("testcases.run") { a -> e.testcases.run(a.intArr(0)) }
	str("testcases.runAll") { e.testcases.runAll() }
	str("testcases.runProject") { e.testcases.runProject() }

	// ---- testcases.scenarios
	str("testcases.scenarios.state") { e.testcases.scenarios.state() }
	unit("testcases.scenarios.select") { a -> e.testcases.scenarios.select(a.int(0), a.int(1)) }
	int("testcases.scenarios.addScenario") { a -> e.testcases.scenarios.addScenario(a.str(0)) }
	int("testcases.scenarios.addStep") { a -> e.testcases.scenarios.addStep(a.int(0), a.str(1)) }
	unit("testcases.scenarios.delete") { a -> e.testcases.scenarios.delete(a.int(0), a.int(1)) }
	unit("testcases.scenarios.move") { a -> e.testcases.scenarios.move(a.int(0), a.int(1), a.int(2)) }
	unit("testcases.scenarios.setProperty") { a -> e.testcases.scenarios.setProperty(a.int(0), a.int(1), a.str(2), a.str(3)) }
	str("testcases.scenarios.check") { a -> e.testcases.scenarios.check(a.int(0), a.int(1), a.str(2)) }
	unit("testcases.scenarios.setMode") { a -> e.testcases.scenarios.setMode(a.str(0)) }
	unit("testcases.scenarios.setBreakpoints") { a -> e.testcases.scenarios.setBreakpoints(a.bool(0)) }
	unit("testcases.scenarios.selectUsecase") { a -> e.testcases.scenarios.selectUsecase(a.int(0)) }
	int("testcases.scenarios.addUsecase") { a -> e.testcases.scenarios.addUsecase(a.str(0)) }
	unit("testcases.scenarios.deleteUsecase") { a -> e.testcases.scenarios.deleteUsecase(a.int(0)) }
	int("testcases.scenarios.duplicateUsecase") { a -> e.testcases.scenarios.duplicateUsecase(a.int(0), a.str(1)) }
	unit("testcases.scenarios.setUsecaseProperty") { a -> e.testcases.scenarios.setUsecaseProperty(a.int(0), a.str(1), a.str(2)) }
	str("testcases.scenarios.checkUsecase") { a -> e.testcases.scenarios.checkUsecase(a.int(0), a.str(1)) }
	unit("testcases.scenarios.runUsecase") { a -> e.testcases.scenarios.runUsecase(a.int(0)) }
	unit("testcases.scenarios.runUsecaseTests") { a -> e.testcases.scenarios.runUsecaseTests(a.int(0)) }
	unit("testcases.scenarios.startRecording") { a -> e.testcases.scenarios.startRecording(a.int(0), a.bool(1), a.int(2), a.int(3)) }
	unit("testcases.scenarios.stopRecording") { e.testcases.scenarios.stopRecording() }
	unit("testcases.scenarios.saveRecording") { e.testcases.scenarios.saveRecording() }
	unit("testcases.scenarios.discardRecording") { e.testcases.scenarios.discardRecording() }
	intArray("testcases.scenarios.recordingDefaults") { e.testcases.scenarios.recordingDefaults() }

	// ---- hdl & hdl.params
	str("hdl.exportInfo") { a -> e.hdl.exportInfo(a.str(0)) }
	str("hdl.export") { a -> e.hdl.export(a.str(0), a.str(1), a.int(2), a.int(3), a.bool(4)) }
	str("hdl.params.definitions") { e.hdl.params.definitions() }
	str("hdl.params.save") { a -> e.hdl.params.save(a.str(0), a.str(1), a.str(2), a.str(3), a.str(4), a.str(5)) }
	unit("hdl.params.remove") { a -> e.hdl.params.remove(a.str(0)) }

	// ---- images
	str("images.importImage") { a -> e.images.importImage(a.str(0), a.str(1)) }
	str("images.describe") { a -> e.images.describe(a.str(0)) }
	unit("images.replaceImage") { a -> e.images.replaceImage(a.str(0), a.str(1)) }

	// ---- docs
	str("docs.circuit") { e.docs.circuit() }
	unit("docs.setCircuitText") { a -> e.docs.setCircuitText(a.str(0)) }
	bool("docs.canShowSelected") { e.docs.canShowSelected() }
	unit("docs.showSelected") { e.docs.showSelected() }
	str("docs.dialog") { e.docs.dialog() }
	unit("docs.closeDialog") { e.docs.closeDialog() }

	// ---- find
	str("find.search") { a -> e.find.search(a.str(0), a.str(1), a.bool(2)) }
	str("find.navigate") { a -> e.find.navigate(a.bool(0)) }
	unit("find.reset") { e.find.reset() }

	// ---- analysis
	int("analysis.unconnected") { a -> e.analysis.unconnected(a.str(0), a.str(1)) }
	unit("analysis.reveal") { a -> e.analysis.reveal(a.str(0), a.int(1)) }
	str("analysis.issues") { e.analysis.issues() }
	unit("analysis.openIssue") { a -> e.analysis.openIssue(a.int(0)) }
	unit("analysis.clearIssues") { e.analysis.clearIssues() }
	str("analysis.log") { e.analysis.log() }
	unit("analysis.clearLog") { e.analysis.clearLog() }
	str("analysis.statistics") { e.analysis.statistics() }
	dbl("analysis.propagationDelay") { e.analysis.propagationDelay() }
	str("analysis.globalTunnels") { e.analysis.globalTunnels() }
	str("analysis.tunnelNames") { e.analysis.tunnelNames() }
	str("analysis.hierarchy") { a -> e.analysis.hierarchy(a.str(0)) }
	optStr("analysis.hierarchyRootName") { e.analysis.hierarchyRootName() }
	unit("analysis.navigateHierarchy") { a -> e.analysis.navigateHierarchy(a.str(0)) }
	unit("analysis.openHierarchyInSideView") { a -> e.analysis.openHierarchyInSideView(a.str(0)) }

	// ---- tools
	unit("tools.setTool") { a -> e.tools.setTool(a.str(0)) }
	unit("tools.toggleGrid") { e.tools.toggleGrid() }
	unit("tools.toggleGridSnap") { e.tools.toggleGridSnap() }
	unit("tools.toggleComponentSnap") { e.tools.toggleComponentSnap() }
	unit("tools.toggleGateMnemonic") { e.tools.toggleGateMnemonic() }
	str("tools.state") { e.tools.state() }
	unit("tools.perform") { a -> e.tools.perform(a.str(0)) }
	unit("tools.changeGateType") { a -> e.tools.changeGateType(a.str(0)) }
	str("tools.extractProblem") { e.tools.extractProblem() }
	unit("tools.extract") { a -> e.tools.extract(a.str(0)) }
	str("tools.beginEditSymbol") { e.tools.beginEditSymbol() }
	canvas("tools.bindSymbolCanvas") { _, s -> e.tools.bindSymbolCanvas(s) }
	unit("tools.undoSymbol") { a -> e.tools.undoSymbol(a.bool(0)) }
	str("tools.symbolHistory") { e.tools.symbolHistory() }
	unit("tools.endEditSymbol") { a -> e.tools.endEditSymbol(a.bool(0)) }
	unit("tools.resetSymbol") { e.tools.resetSymbol() }
	str("tools.ports") { e.tools.ports() }
	bool("tools.canEditPorts") { e.tools.canEditPorts() }
	str("tools.renamePort") { a -> e.tools.renamePort(a.int(0), a.str(1)) }
	unit("tools.focusPort") { a -> e.tools.focusPort(a.int(0), a.bool(1)) }
	str("tools.embedThemes") { e.tools.embedThemes() }
	str("tools.embedCode") { a -> e.tools.embedCode(a.str(0)) }
	str("tools.figures") { e.tools.figures() }
	asyncStr("tools.figureThumbnail") { a, done -> e.tools.figureThumbnailAsync(a.str(0), a.int(1), a.int(2), a.dbl(3), done) }
	unit("tools.placeFigure") { a -> e.tools.placeFigure(a.str(0)) }

	// ---- libraryManager
	str("libraryManager.tree") { e.libraryManager.tree() }
	str("libraryManager.addFolder") { a -> e.libraryManager.addFolder(a.str(0), a.str(1)) }
	str("libraryManager.folder") { a -> e.libraryManager.folder(a.str(0)) }
	unit("libraryManager.renameFolder") { a -> e.libraryManager.renameFolder(a.str(0), a.str(1)) }
	unit("libraryManager.deleteFolder") { a -> e.libraryManager.deleteFolder(a.str(0)) }
	bool("libraryManager.canMove") { a -> e.libraryManager.canMove(a.str(0), a.str(1)) }
	bool("libraryManager.move") { a -> e.libraryManager.move(a.str(0), a.str(1), a.int(2)) }
	unit("libraryManager.moveItem") { a -> e.libraryManager.moveItem(a.str(0), a.str(1)) }
	str("libraryManager.createCircuit") { a -> e.libraryManager.createCircuit(a.str(0), a.str(1), a.str(2)) }
	str("libraryManager.properties") { e.libraryManager.properties() }
	unit("libraryManager.setProperties") { a -> e.libraryManager.setProperties(a.str(0)) }
	str("libraryManager.list") { e.libraryManager.list() }
	str("libraryManager.create") { a -> e.libraryManager.create(a.str(0), a.str(1), a.str(2)) }
	unit("libraryManager.open") { a -> e.libraryManager.open(a.str(0)) }
	unit("libraryManager.close") { e.libraryManager.close() }
	unit("libraryManager.rename") { a -> e.libraryManager.rename(a.str(0), a.str(1)) }
	str("libraryManager.usedBy") { a -> e.libraryManager.usedBy(a.str(0)) }
	unit("libraryManager.delete") { a -> e.libraryManager.delete(a.str(0)) }
	str("libraryManager.exportLibrary") { a -> e.libraryManager.exportLibrary(a.str(0), a.optBool(1, false), if (a.size > 2) a.str(2) else "") }
	str("libraryManager.importLibrary") { a -> e.libraryManager.importLibrary(a.str(0), a.bool(1)) }
	str("libraryManager.missingInImport") { a -> e.libraryManager.missingInImport(a.str(0)) }
	str("libraryManager.imports") { e.libraryManager.imports() }
	str("libraryManager.known") { a -> e.libraryManager.known(a.str(0)) }
	unit("libraryManager.addImport") { a -> e.libraryManager.addImport(a.str(0)) }
	unit("libraryManager.removeImport") { a -> e.libraryManager.removeImport(a.str(0)) }

	// ---- ai
	str("ai.info") { e.ai.info() }
	str("ai.prepare") { a -> e.ai.prepare(a.str(0)) }
	str("ai.complete") { a -> e.ai.complete(a.str(0), a.str(1), a.str(2)) }
	str("ai.applyPending") { a -> e.ai.applyPending(a.bool(0)) }
	unit("ai.clear") { e.ai.clear() }

	// ---- help
	str("help.manualUrl") { e.help.manualUrl() }
	optStr("help.selectionUrl") { e.help.selectionUrl() }
	optStr("help.paletteUrl") { a -> e.help.paletteUrl(a.str(0)) }

	// ---- poster
	str("poster.options") { e.poster.options() }
	asyncOptStr("poster.render") { a, done ->
		e.poster.renderAsync(a.strArr(0), a.str(1), a.str(2), a.bool(3), a.dbl(4), done)
	}

	// ---- simulation
	str("simulation.state") { e.simulation.state() }
	unit("simulation.toggle") { a -> e.simulation.toggle(a.str(0)) }
	unit("simulation.setNoise") { a -> e.simulation.setNoise(a.str(0)) }
	unit("simulation.setConflictBehaviour") { a -> e.simulation.setConflictBehaviour(a.str(0)) }
	unit("simulation.setScenarioMode") { a -> e.simulation.setScenarioMode(a.str(0)) }
	unit("simulation.setCurrentFlow") { a -> e.simulation.setCurrentFlow(a.int(0), a.bool(1)) }
	str("simulation.resetExecutionTime") { e.simulation.resetExecutionTime() }
	unit("simulation.focusPart") { a -> e.simulation.focusPart(a.int(0)) }
	unit("simulation.operatePart") { a -> e.simulation.operatePart(a.bool(0)) }

	// ---- exporter
	str("exporter.themes") { e.exporter.themes() }
	str("exporter.drawingSize") { e.exporter.drawingSize() }
	str("exporter.svg") { a -> e.exporter.svg(a.str(0), a.bool(1)) }
	asyncStr("exporter.rasterImage") { a, done ->
		e.exporter.rasterImageAsync(a.int(0), a.int(1), a.dbl(2), a.str(3), a.bool(4), a.str(5), done)
	}
	str("exporter.vcd") { e.exporter.vcd() }
	str("exporter.circuitBundle") { a -> e.exporter.circuitBundle(a.str(0)) }
	str("exporter.importCircuitBundle") { a -> e.exporter.importCircuitBundle(a.str(0), a.str(1), a.bool(2), a.bool(3)) }
}

/** Creates the singleton [AntaresWebEditor] instance and builds its method dispatch table. */
@JsExport
fun createAntaresEditor(
	readFile: (String) -> String?,
	writeFile: (String, String) -> Unit,
	removeFile: (String) -> Unit,
	dataUrl: String,
	onChange: () -> Unit,
	onMessage: (String, String, String) -> Unit,
	onConfirm: (String, (Boolean) -> Unit) -> Unit,
) {
	val store = WebFileStore(readFile, writeFile, removeFile)
	val editor = AntaresWebEditor(store, dataUrl, onChange, onMessage, onConfirm)
	WebEngineHolder.editor = editor
	WebEngineHolder.registry = buildRegistry(editor)
}

/**
 * Loads translations and initializes the editor created by [createAntaresEditor]. [settingsJson] holds the user's
 * `language` code and display `preferences` (see [AntaresWebEditor.startAsync]).
 */
@JsExport
fun startAntaresEditor(
	dark: Boolean,
	settingsJson: String,
	onDone: () -> Unit,
	onError: (String) -> Unit,
) {
	WebEngineHolder.requireEditor().startAsync(dark, settingsJson, onDone, onError)
}

/** Calls a synchronous editor method by dot-separated [path] with JSON array [argsJson]. */
@JsExport
fun callAntares(path: String, argsJson: String): String =
	WebEngineHolder.requireRegistry().callSync(path, argsJson)

/** Calls a sync or async editor method by dot-separated [path] with JSON array [argsJson]. */
@JsExport
fun callAntaresAsync(
	path: String,
	argsJson: String,
	onSuccess: (String) -> Unit,
	onError: (String) -> Unit,
) {
	WebEngineHolder.requireRegistry().callAsync(path, argsJson, onSuccess, onError)
}

/** Binds [surface] to a canvas-binding method at dot-separated [path] with preceding JSON [argsJson]. */
@JsExport
fun bindAntaresCanvas(path: String, argsJson: String, surface: CanvasSurface) {
	WebEngineHolder.requireRegistry().bindCanvas(path, argsJson, surface)
}
