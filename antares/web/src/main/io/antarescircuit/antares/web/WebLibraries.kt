package io.antarescircuit.antares.web

import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.antares.model.gate.CurrentDefaultPropagationDelay
import io.antarescircuit.antares.model.gate.UndefinedGateInputBehavior
import io.antarescircuit.antares.model.input.CurrentSwitchPropagationDelay
import io.antarescircuit.jabbah.base.JsExportable
import io.antarescircuit.jabbah.base.Language
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.richtext.RichText
import io.antarescircuit.jabbah.edit.auth.EditAuthModule
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Name
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import io.antarescircuit.jabbah.graph.library.*
import io.antarescircuit.jabbah.graph.library.dictionary.LibraryDictionaryEntry
import io.antarescircuit.jabbah.graph.model.port.InconsistentNetError
import io.antarescircuit.jabbah.graph.project.Project
import io.antarescircuit.jabbah.graph.project.ProjectModule
import io.antarescircuit.jabbah.io.TreeXmlReader
import io.antarescircuit.jabbah.io.StorableCloner
import io.antarescircuit.jabbah.io.StoreXmlReader
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Project structure and user libraries, like the desktop's library tree (`LibraryTreeViewActionsSwing`:
 * folders, moving items by drag and drop, project/library properties) and its library dialogs
 * (`LibraryPersistencePanel`, `CreateLibraryPanel`, `LibrarySelectionPanel`, `RemoveLibraryAction`).
 *
 * Tree operations work on the open project or user library ([LibraryHolder.l]). Tree nodes are addressed by
 * their path, the dot-separated indexes from the library root (e.g. `"2.0"`; `""` is the root itself).
 */
@JsExportable
class WebLibraries internal constructor(private val ctx: WebEditorContext) {

	private val holder get() = LibraryModule.libraryHolder
	private val management get() = LibraryModule.libraryManagementService
	private val userDictionary get() = LibraryModule.userLibraryDictionaryService
	private val systemDictionary get() = LibraryModule.systemLibraryDictionaryService
	private val user get() = EditAuthModule.userHolder.user.identity
	private val treeController get() = ctx.frame().graphPanelViewController.libraryPanelController.libraryTreeViewController

	private fun plain(text: String?): String = RichText.stripToPlainText(text ?: "")

	private fun current(): Library = holder.l ?: throw IllegalStateException("No project open")

	private fun checkEditing() {
		check(!ctx.frame().applicationModeHolder.currentMode.isExecute()) { Translations.getString("web.library.stopSimulation") }
	}

	/** ---- Tree of the open project or library */

	/**
	 * Returns the open project or library as JSON tree: kind (project|library), uuid, name and children.
	 * Folders have kind, path, name and children; items have kind, path, uuid, key (circuits), name, type,
	 * isDefault and isOpen.
	 */
	fun tree(): String = ctx.guarded("null") {
		val library = holder.l ?: return@guarded "null"
		val kind = if (library is Project) "project" else "library"
		val name = displayName(library.name.value)
		val children = nodes(library, library, "", openItemUuid)
		toJson(jObj {
			"kind" to kind
			"uuid" to library.uuid.id
			"name" to name
			"children" to children
		})
	}

	private val openItemUuid: String?
		get() = (ctx.dataController().data?.savable as? AbstractLibraryItemSavable)?.item?.let { WebItemKinds.uuidOf(it) }

	private fun nodes(library: Library, directory: LibraryDirectory, prefix: String, current: String?): JsonArray =
		jArr(directory.getItems().mapIndexedNotNull { index, item ->
			val path = if (prefix.isEmpty()) "$index" else "$prefix.$index"
			val name = displayName(item.name.value)
			val kind = WebItemKinds.kindOf(item)
			when {
				item is LibraryDirectory -> {
					val children = nodes(library, item, path, current)
					jObj {
						"kind" to "folder"
						"path" to path
						"name" to name
						"children" to children
					}
				}
				kind != null -> {
					val uuid = WebItemKinds.uuidOf(item)
					val key = (item as? LibraryElement)?.let { ctx.library().keyFor(library, it) }
					val type = (item as? ContainerLibraryElement)?.graphType?.toString()
					val isDefault = item is ContainerLibraryElement && library.defaultElementUUID == item.uuid
					jObj {
						"kind" to kind
						"path" to path
						"uuid" to uuid
						"key" to key
						"name" to name
						"type" to type
						"isDefault" to isDefault
						"isOpen" to (uuid == current)
					}
				}
				else -> null
			}
		})

	private fun itemAt(path: String): LibraryItem {
		val library = current()
		if (path.isEmpty()) return library
		return path.split('.').fold<String, LibraryItem>(library) { item, index ->
			(item as LibraryDirectory).getItems()[index.toInt()]
		}
	}

	private fun directoryAt(path: String): LibraryDirectory =
		itemAt(path) as? LibraryDirectory ?: throw IllegalArgumentException("Not a folder: $path")

	private fun pathOf(directory: LibraryDirectory, item: LibraryItem, prefix: String = ""): String? {
		directory.getItems().forEachIndexed { index, child ->
			val path = if (prefix.isEmpty()) "$index" else "$prefix.$index"
			if (child === item) return path
			if (child is LibraryDirectory) pathOf(child, item, path)?.let { return it }
		}
		return null
	}

	/** Adds a folder named [name] to folder [parent] and returns the new folder's path. */
	fun addFolder(parent: String, name: String): String = ctx.guarded("") {
		checkEditing()
		require(name.isNotBlank()) { Translations.getString("edit.property.name.empty.error") }
		val library = current()
		val folder = library.libraryService.addFolder(library, TranslatableText(name.trim()), directoryAt(parent))
		ctx.notifyChanged()
		pathOf(library, folder) ?: ""
	}

	/** Describes folder [path] as JSON: name (translations by language code) and counts of its contents. */
	fun folder(path: String): String = ctx.guarded("null") {
		val folder = directoryAt(path)
		val (circuits, items, folders) = countContents(folder)
		val name = translations(folder.name.translation)
		toJson(jObj {
			"name" to name
			"circuits" to circuits
			"items" to items
			"folders" to folders
		})
	}

	/** Counts the circuits, other items and folders below [directory]. */
	private fun countContents(directory: LibraryDirectory): Triple<Int, Int, Int> {
		var circuits = 0
		var items = 0
		var folders = 0
		fun count(d: LibraryDirectory) {
			d.getItems().forEach {
				when (it) {
					is LibraryDirectory -> { folders++; count(it) }
					is ContainerLibraryElement -> circuits++
					else -> items++
				}
			}
		}
		count(directory)
		return Triple(circuits, items, folders)
	}

	/** Renames folder [path]; [name] is a JSON object of translations by language code, e.g. `{"en":"Adders"}`. */
	fun renameFolder(path: String, name: String) = ctx.guarded(Unit) {
		checkEditing()
		val folder = directoryAt(path)
		require(folder !is Library)
		folder.library!!.libraryService.renameDirectory(folder, translatable(parseJson(name)))
		ctx.notifyChanged()
	}

	/** Deletes the empty folder [path], like the desktop's `DeleteLibraryFolderAction`. */
	fun deleteFolder(path: String) = ctx.guarded(Unit) {
		checkEditing()
		val folder = directoryAt(path)
		require(folder !is Library)
		require(folder.isEmpty()) { Translations.getString("graph.action.deleteLibraryDirectory.nonEmpty.msg") }
		val library = current()
		library.libraryService.removeLibraryItem(library, folder)
		ctx.notifyChanged()
	}

	/** Whether item or folder [source] may be moved into folder [target] (desktop: `LibraryTreeViewController.allowMove`). */
	fun canMove(source: String, target: String): Boolean = ctx.guarded(false) {
		if (source.isEmpty() || ctx.frame().applicationModeHolder.currentMode.isExecute()) return@guarded false
		val item = itemAt(source)
		val destination = directoryAt(target)
		// A folder can't be moved into itself or one of its sub-folders
		if (item is LibraryDirectory && (item === destination || item.containsRecursively(destination))) return@guarded false
		treeController.allowMove(item, destination)
	}

	/**
	 * Moves item or folder [source] into folder [target] at [index] (counted with the item still at its old
	 * position; -1 appends), like dropping it in the desktop's library tree. Returns false if it may not be moved there.
	 */
	fun move(source: String, target: String, index: Int): Boolean = ctx.guarded(false) {
		if (!canMove(source, target)) return@guarded false
		moveImpl(itemAt(source), directoryAt(target), index)
		true
	}

	/** Moves the item with [uuid] (e.g. one that was just created) to the end of folder [target]. */
	fun moveItem(uuid: String, target: String) = ctx.guarded(Unit) {
		val item = ctx.library().item(uuid) ?: return@guarded
		val destination = directoryAt(target)
		if (destination.contains(item) || !treeController.allowMove(item, destination)) return@guarded
		moveImpl(item, destination, -1)
	}

	private fun moveImpl(item: LibraryItem, destination: LibraryDirectory, index: Int) {
		val library = current()
		val origin = library.libraryService.getDirectoryOf(library, item)
		var newIndex = if (index < 0) destination.size else index
		if (origin === destination) {
			val oldIndex = origin.indexOf(item)
			if (oldIndex < newIndex) newIndex--
			if (oldIndex == newIndex) return
		}
		library.libraryService.move(library, item, destination, newIndex)
		ctx.notifyChanged()
	}

	/** Creates a circuit in folder [folder] and opens it. [type] is "digital" or "analog". Returns its UUID. */
	fun createCircuit(name: String, type: String, folder: String): String = ctx.guarded("") {
		checkEditing()
		val library = current()
		val directory = directoryAt(folder)
		val graphType = if (type == "analog") AntaresGraphTypes.Analog else AntaresGraphTypes.Digital
		MetaGraph.validateName(TranslatableText(name))
		ctx.saveNow()
		if (graphType == AntaresGraphTypes.Analog) useAnalogComponents(library)
		val element = library.libraryService.addContainerLibraryElement(library, MetaGraph.create(TranslatableText(name), graphType), directory)
		ctx.openItem(element.uuid.id)
		element.uuid.id
	}

	/** ---- Properties of the open project or library */

	/**
	 * Describes the open project or library as JSON, like the desktop's `LibraryPropertiesPanel`: kind, name and
	 * description (translations by language code), the library preferences (settings stored with the project, which override the user's preferences) and statistics.
	 */
	fun properties(): String = ctx.guarded("null") {
		val library = holder.l ?: return@guarded "null"
		val kind = if (library is Project) "project" else "library"
		val name = translations(library.name.translation)
		val description = translations(library.description.translation)
		val preferences = jArr(PREFERENCES.map { p -> p.describe(library.preferences) })
		val (circuits, items, folders) = countContents(library)
		val imports = jArrStr(library.expandedImports.libraries.filter { it.uuid != library.uuid }.map { displayName(it.name.value) })
		toJson(jObj {
			"kind" to kind
			"uuid" to library.uuid.id
			"name" to name
			"description" to description
			"preferences" to preferences
			"circuits" to circuits
			"items" to items
			"folders" to folders
			"imports" to imports
		})
	}

	/**
	 * Updates the open project or library from JSON: name and description (translations by language code)
	 * and preferences (by key).
	 */
	fun setProperties(json: String) = ctx.guarded(Unit) {
		checkEditing()
		val library = current()
		val data = parseJson(json).jsonObject
		val name = translatable(data["name"])
		require(!name.isEmpty) { Translations.getString("library.emptyName.msg") }
		val description = translatable(data["description"])
		// The visibility only matters to the desktop's cloud libraries, so it is kept
		val properties = LibraryProperties(name, description, library.visibility, library.author)
		ctx.saveNow()
		if (library is Project) {
			val service = ProjectModule.projectManagementService
			require(!service.existsName(name, except = library.uuid)) { Translations.getString("library.duplicate.msg", displayName(name.getTranslation())) }
			service.update(properties)
		} else {
			require(!management.existsName(name, except = library.uuid)) { Translations.getString("library.duplicate.msg", displayName(name.getTranslation())) }
			management.update(library, properties)
		}
		val values = data["preferences"] as? JsonObject
		if (values != null) {
			PREFERENCES.forEach { p ->
				val elem = values[p.key]
				if (elem != null && elem !is JsonNull) p.set(library.preferences, jsonElementToKotlin(elem))
			}
			library.libraryService.storeLibrary(library)
		}
		ctx.notifyChanged()
	}

	private fun translations(text: TranslatableText): JsonObject = jObj {
		Language.entries.forEach { language ->
			language.code to (if (text.hasTranslation(language)) text.getTranslation(language) else "")
		}
	}

	private fun translatable(value: JsonElement?): TranslatableText {
		var text = TranslatableText()
		val map = value as? JsonObject ?: return text
		Language.entries.forEach { language ->
			val translation = map[language.code]?.jsonPrimitive?.contentOrNull?.trim()?.let(::nameFromDisplay)
			if (!translation.isNullOrEmpty()) text = text.withTranslation(language, translation)
		}
		return text
	}

	/** ---- User libraries */

	/** Lists the user libraries as JSON: uuid, name, description and whether it is open. */
	fun list(): String = ctx.guarded("[]") {
		val open = holder.l?.uuid
		toJson(userDictionary.getEntries()
			.map { entry -> displayName(entry.name.value) to entry }
			.sortedBy { it.first.lowercase() }
			.map { (name, entry) ->
				val description = plain(entry.description.value)
				val isOpen = entry.uuid == open
				jObj {
					"uuid" to entry.uuid.id
					"name" to name
					"description" to description
					"isOpen" to isOpen
				}
			})
	}

	/**
	 * Creates a user library (desktop: `CreateLibraryPanel`) importing library [importUuid] (or none if empty),
	 * and returns its UUID.
	 */
	fun create(name: String, description: String, importUuid: String): String = ctx.guarded("") {
		val text = TranslatableText(name.trim())
		require(!text.isEmpty && name.isNotBlank()) { Translations.getString("library.emptyName.msg") }
		require(!management.existsName(text)) { Translations.getString("library.duplicate.msg", name.trim()) }
		val properties = LibraryProperties(text, if (description.isBlank()) TranslatableText() else TranslatableText(description.trim()))
		val import = importUuid.takeIf { it.isNotEmpty() }?.let { LibraryIdentification(UUID(it), user) }
		val library = management.create(properties, import)
		ctx.notifyChanged()
		library.uuid.id
	}

	/** Opens user library [uuid] for editing in place of the open project, with its default or first circuit. */
	fun open(uuid: String) = ctx.guarded(Unit) {
		ctx.saveNow()
		val modeHolder = ctx.frame().applicationModeHolder
		if (modeHolder.currentMode.isExecute()) modeHolder.setMode(ApplicationMode.EDIT) {}
		ctx.editor.commandManager.reset()
		val id = LibraryIdentification(UUID(uuid), user)
		val library = management.loadLibrary(id)
		val first = library.defaultElementUUID ?: library.firstLocalItemOrNull { it is ContainerLibraryElement }?.let { (it as ContainerLibraryElement).uuid }
		ctx.dataController().openLibrary(id, first)
		ctx.notifyChanged()
	}

	/** Closes the open project or library. */
	fun close() = ctx.guarded(Unit) {
		ctx.saveNow()
		val modeHolder = ctx.frame().applicationModeHolder
		if (modeHolder.currentMode.isExecute()) modeHolder.setMode(ApplicationMode.EDIT) {}
		ctx.editor.commandManager.reset()
		ctx.dataController().closeData()
		holder.l = null
		ctx.notifyChanged()
	}

	/** Renames user library [uuid] (in the current language). */
	fun rename(uuid: String, name: String) = ctx.guarded(Unit) {
		require(name.isNotBlank()) { Translations.getString("library.emptyName.msg") }
		val id = UUID(uuid)
		val library = holder.l?.takeIf { it.uuid == id } ?: management.loadLibrary(LibraryIdentification(id, user))
		val newName = library.name.translation.withTranslation(System.currentLanguage(), nameFromDisplay(name.trim()))
		require(!management.existsName(newName, except = id)) { Translations.getString("library.duplicate.msg", name.trim()) }
		management.update(library, LibraryProperties.ofLibrary(library).copy(name = newName))
		ctx.notifyChanged()
	}

	/** Lists the names of projects and user libraries that import library [uuid], as JSON array. */
	fun usedBy(uuid: String): String = ctx.guarded("[]") {
		val id = UUID(uuid)
		fun imports(load: () -> Library): Boolean = try {
			load().importedLibraryIds.contains(id)
		} catch (_: Throwable) {
			false
		}
		val projects = ProjectModule.projectManagementService.getProjectDirectoryEntries()
			.filter { e -> imports { ProjectModule.projectManagementService.load(LibraryIdentification(e.uuid, user)) } }
		val libraries = userDictionary.getEntries()
			.filter { e -> e.uuid != id && imports { management.loadLibrary(LibraryIdentification(e.uuid, user)) } }
		toJson(jArrStr((projects + libraries).map { displayName(it.name.value) }))
	}

	/** Deletes user library [uuid] with all its files. The open library can't be deleted. */
	fun delete(uuid: String) = ctx.guarded(Unit) {
		val id = UUID(uuid)
		require(holder.l?.uuid != id) { Translations.getString("web.library.deleteOpen") }
		deleteFiles(id)
		reopenIfUsing(id)
		ctx.notifyChanged()
	}

	private fun deleteFiles(id: UUID) {
		// Projects that use it can still name it
		runCatching { management.loadLibrary(LibraryIdentification(id, user)) }.getOrNull()?.let { ctx.library().known.remember(it) }
		val files = ctx.library().filesOf(prefixOf(id.id))
		management.delete(LibraryIdentification(id, user))
		files.forEach { ctx.library().store.remove(it) }
	}

	/**
	 * Opens the open project or library again if it uses library [id], which was just imported, replaced or deleted,
	 * so that its parts, palette and documentation come from the library as it is now.
	 */
	private fun reopenIfUsing(id: UUID) {
		val open = holder.l ?: return
		if (open.uuid != id && open.expandedImports.contains(id)) ctx.reopen()
	}

	private fun prefixOf(uuid: String) = "${WebPersistence.USER}/$uuid/"

	/**
	 * Exports user library [uuid] with all its files as JSON (format `antares-library`), see [importLibrary]: with the
	 * stored contents of its non-volatile parts if [withData] (for copies kept in the browser), and remembering that it
	 * went to file [fileName] if set (see [WebKnownLibraries]).
	 */
	fun exportLibrary(uuid: String, withData: Boolean = false, fileName: String = ""): String = ctx.guarded("") {
		if (holder.l?.uuid?.id == uuid) ctx.saveNow()
		val entry = userDictionary.getEntry(UUID(uuid)) ?: throw IllegalArgumentException("Unknown library $uuid")
		val prefix = prefixOf(uuid)
		val web = ctx.library()
		val library = management.loadLibrary(LibraryIdentification(UUID(uuid), user))
		if (fileName.isNotEmpty()) web.known.remember(library, fileName)
		val files = jObj {
			web.filesOf(prefix).forEach { path -> set(path.removePrefix(prefix), web.store.read(path)) }
			if (withData) web.dataFileNamesOf(library).forEach { name -> web.store.read("$prefix$name")?.let { set(name, it) } }
		}
		val name = displayName(entry.name.value)
		toJson(jObj {
			"format" to EXPORT_FORMAT
			"version" to 1
			"uuid" to uuid
			"name" to name
			"files" to files
		})
	}

	/** The library in exported library [data] (see [exportLibrary]), or null if it isn't one. */
	private fun libraryOf(data: JsonObject): Library? {
		if (data["format"]?.jsonPrimitive?.contentOrNull != EXPORT_FORMAT) return null
		val xml = (data["files"] as? JsonObject)?.get("library.xml")?.jsonPrimitive?.contentOrNull ?: return null
		val library = try {
			StoreXmlReader(TreeXmlReader(xml)).readStorable() as? Library
		} catch (_: Throwable) {
			null
		}
		return library?.takeIf { it !is Project && !it.isSystem && !systemDictionary.contains(it.uuid) }
	}

	/**
	 * Imports a user library exported by [exportLibrary] (or read from a desktop `.acl` file), like the desktop's
	 * `LibraryImportProcess`. Returns JSON with status (`ok`, `exists`, `nameExists`, `staleReference`, `open`
	 * or `invalid`), uuid and name. An existing library with the same UUID is only replaced if [replace] is set.
	 * With `"copy": true` in [json], the library is imported as a new library, with new UUIDs for it and its circuits
	 * (so that projects can use both), and with `"rename"` under that name. `"fileName"` is the file it came from.
	 */
	fun importLibrary(json: String, replace: Boolean): String = ctx.guarded("""{"status":"invalid"}""") {
		var data = parseJson(json).jsonObject
		fun result(status: String, uuid: String = "", name: String = "") = toJson(jObj {
			"status" to status
			"uuid" to uuid
			"name" to name
		})
		var library = libraryOf(data) ?: return@guarded result("invalid")
		if (data["copy"]?.jsonPrimitive?.booleanOrNull == true) {
			data = withNewUuids(data, library)
			library = libraryOf(data) ?: return@guarded result("invalid")
		}
		val files = data["files"] as JsonObject
		val read = { name: String -> files[name]?.jsonPrimitive?.contentOrNull }
		data["rename"]?.jsonPrimitive?.contentOrNull?.let { library.name = Name(TranslatableText(nameFromDisplay(it.trim()))) }
		val uuid = library.uuid
		val name = displayName(library.name.value)
		val exists = userDictionary.contains(uuid)
		when {
			exists && holder.l?.uuid == uuid -> return@guarded result("open", uuid.id, name)
			exists && !replace -> return@guarded result("exists", uuid.id, name)
			management.existsName(library.name.translation, except = uuid) -> return@guarded result("nameExists", uuid.id, name)
			library.importedLibraryIds.any { !userDictionary.contains(it) && !systemDictionary.contains(it) } ->
				return@guarded result("staleReference", uuid.id, name)
		}
		if (exists) deleteFiles(uuid)
		// The author stays (see AntaresModuleJs): it tells whose library it is, also on the desktop
		val web = ctx.library()
		val prefix = prefixOf(uuid.id)
		(web.fileNamesOf(library) + web.dataFileNamesOf(library)).forEach { file -> read(file)?.let { web.store.write("$prefix$file", it) } }
		web.store.write("${prefix}library.xml", StorableCloner.serialize(library))
		userDictionary.add(library)
		web.known.remember(library, data["fileName"]?.jsonPrimitive?.contentOrNull)
		reopenIfUsing(uuid)
		ctx.notifyChanged()
		result("ok", uuid.id, name)
	}

	/**
	 * Exported library [data] of [library] with new UUIDs for the library and its circuits, also where its circuits use
	 * each other as sub-circuits. A copy with the same circuit UUIDs would make sub-circuits ambiguous in projects that
	 * use both libraries.
	 */
	private fun withNewUuids(data: JsonObject, library: Library): JsonObject {
		val ids = (listOf(library.uuid) + library.allLocalItems { it is ContainerLibraryElement }.map { (it as ContainerLibraryElement).uuid })
			.associate { it.id to System.createUUID().id }
		val pattern = Regex(ids.keys.joinToString("|") { Regex.escape(it) })
		fun renew(text: String) = pattern.replace(text) { ids.getValue(it.value) }
		val files = (data["files"] as JsonObject).entries.associate { (name, content) ->
			// Images keep their contents (`data:` URLs)
			val text = content.jsonPrimitive.contentOrNull
			renew(name) to if (text != null && !text.startsWith("data:")) JsonPrimitive(renew(text)) else content
		}
		return JsonObject(data + ("files" to JsonObject(files)))
	}

	/**
	 * Lists what replacing the stored user library with exported library [json] (e.g. an older version) would break,
	 * as JSON array of name, reason and usedIn: the items [json] lacks (reason `missing`), and the circuits used as
	 * sub-circuits whose pins differ in [json] (reason `pins`). usedIn names the projects and libraries with circuits
	 * that use the item as sub-circuit.
	 */
	fun missingInImport(json: String): String = ctx.guarded("[]") {
		val data = parseJson(json).jsonObject
		val incoming = libraryOf(data) ?: return@guarded "[]"
		if (!userDictionary.contains(incoming.uuid)) return@guarded "[]"
		val existing = management.loadLibrary(LibraryIdentification(incoming.uuid, user))
		val files = data["files"] as JsonObject
		val kept = incoming.allLocalItems { true }.mapNotNullTo(HashSet()) { WebItemKinds.uuidOf(it) }
		val web = ctx.library()
		// The circuit files of the projects and other libraries that use the library
		val usesLibrary = { load: () -> Library -> runCatching { load().expandedImports.contains(incoming.uuid) }.getOrDefault(false) }
		val folders = ProjectModule.projectManagementService.getProjectDirectoryEntries()
			.filter { e -> usesLibrary { ProjectModule.projectManagementService.load(LibraryIdentification(e.uuid, user)) } }
			.map { it to "${WebPersistence.PROJECTS}/${it.uuid.id}/" } +
			userDictionary.getEntries()
				.filter { e -> e.uuid != incoming.uuid && usesLibrary { management.loadLibrary(LibraryIdentification(e.uuid, user)) } }
				.map { it to prefixOf(it.uuid.id) }
		val circuits = folders.map { (entry, prefix) ->
			displayName(entry.name.value) to web.filesOf(prefix).filter { it.endsWith(".cir") }.mapNotNull { web.store.read(it) }
		}
		fun usages(item: LibraryItem): List<String> {
			val uuid = (item as? ContainerLibraryElement)?.uuid?.id ?: return emptyList()
			// Parts that use it, not circuits that only have the same UUID in their own symbol (`<subGraphVertice …>`)
			val reference = Regex("<subGraphVerticeRef\\b[^>]*\\buuid='${Regex.escape(uuid)}'")
			return circuits.filter { (_, contents) -> contents.any { reference.containsMatchIn(it) } }.map { it.first }
		}
		fun item(item: LibraryItem, reason: String, usedIn: List<String>) = jObj {
			"name" to displayName(item.name.value)
			"reason" to reason
			"usedIn" to jArrStr(usedIn)
		}
		val missing = existing.allLocalItems { WebItemKinds.uuidOf(it).let { id -> id != null && id !in kept } }
			.map { item(it, "missing", usages(it)) }
		// Wires to pins that are gone or changed would be lost; only matters for circuits that are used
		val changed = existing.allLocalItems { it is ContainerLibraryElement && it.uuid.id in kept }.mapNotNull { element ->
			val uuid = (element as ContainerLibraryElement).uuid.id
			val before = pinsOf(web.store.read("${prefixOf(incoming.uuid.id)}$uuid.cir"))
			val after = pinsOf(files["$uuid.cir"]?.jsonPrimitive?.contentOrNull)
			if (before == after) return@mapNotNull null
			usages(element).takeIf { it.isNotEmpty() }?.let { item(element, "pins", it) }
		}
		toJson(missing + changed)
	}

	/** ---- Libraries imported by the open project or library */

	/**
	 * Lists all system and user libraries as JSON with whether the open project or library imports them:
	 * uuid, name, description, system, imported (directly), indirect (through another library) and
	 * cyclic (a library that imports the open library and can't be imported by it), isDefault (the standard
	 * library that new projects and libraries import) and missing (a library the open one imports that isn't in this
	 * browser, e.g. because a project was shared without it).
	 */
	fun imports(): String = ctx.guarded("[]") {
		val open = holder.l
		val direct = open?.importedLibraryIds ?: emptySet()
		val expanded = open?.expandedImports
		fun entry(e: LibraryDictionaryEntry, system: Boolean): Pair<String, JsonObject> {
			val imported = direct.contains(e.uuid)
			val indirect = !imported && expanded?.contains(e.uuid) == true
			val isDefault = e.uuid == LibraryModule.DEF_LIBRARY_UUID
			val cyclic = !system && open != null && open !is Project && try {
				management.loadLibrary(LibraryIdentification(e.uuid, user)).expandedImports.contains(open.uuid)
			} catch (_: Throwable) {
				false
			}
			val name = displayName(e.name.value)
			val description = plain(e.description.value)
			return name to jObj {
				"uuid" to e.uuid.id
				"name" to name
				"description" to description
				"system" to system
				"imported" to imported
				"indirect" to indirect
				"cyclic" to cyclic
				"isDefault" to isDefault
				"missing" to false
			}
		}
		val system = systemDictionary.getEntries().map { entry(it, true).second }
		val users = userDictionary.getEntries().filter { it.uuid != open?.uuid }.map { entry(it, false) }
			.sortedBy { it.first.lowercase() }.map { it.second }
		val missing = direct.filter { !systemDictionary.contains(it) && !userDictionary.contains(it) }.map { uuid ->
			val known = ctx.library().known.get(uuid.id)
			jObj {
				"uuid" to uuid.id
				"name" to (known?.name ?: Translations.getString("web.library.missing.name"))
				"file" to known?.file
				"description" to ""
				"system" to false
				"imported" to true
				"indirect" to false
				"cyclic" to false
				"isDefault" to false
				"missing" to true
			}
		}
		toJson(system + missing + users)
	}

	/**
	 * What this browser knows about libraries [uuids] (a JSON array), e.g. missing ones of an imported project: JSON
	 * array of uuid, name and file (null if unknown).
	 */
	fun known(uuids: String): String = ctx.guarded("[]") {
		val known = ctx.library().known
		toJson((parseJson(uuids) as JsonArray).map { it.jsonPrimitive.content }.map { uuid ->
			val entry = known.get(uuid)
			val name = userDictionary.getEntry(UUID(uuid))?.let { displayName(it.name.value) } ?: entry?.name
			jObj {
				"uuid" to uuid
				"name" to name
				"file" to entry?.file
			}
		})
	}

	/** Makes the components of library [uuid] available in the open project or library. */
	fun addImport(uuid: String) = ctx.guarded(Unit) {
		checkEditing()
		val open = current()
		val id = UUID(uuid)
		require(id != open.uuid && !open.importedLibraryIds.contains(id))
		open.libraryService.addImport(open, id)
		ctx.notifyChanged()
	}

	/**
	 * Removes library [uuid] from the imports of the open project or library, unless its circuits use components
	 * of it (desktop: `RemoveLibraryAction`).
	 */
	fun removeImport(uuid: String) = ctx.guarded(Unit) {
		checkEditing()
		val open = current()
		val id = UUID(uuid)
		val target = open.expandedImports.libraries.firstOrNull { it.uuid == id } ?: return@guarded
		ctx.saveNow()
		val evaluation = open.libraryService.evaluateLibraryReferences(open, target)
		if (evaluation.hasNonSystemReferences) {
			val key = if (open is Project) "library.removeImport.stateReferenceFromProject.txt" else "library.removeImport.staleReferenceFromLibrary.txt"
			throw IllegalArgumentException(Translations.getString(key).replace("\n", " "))
		}
		val service: AbstractLibraryManagementService = if (open is Project) ProjectModule.projectManagementService else management
		service.removeImport(id, evaluation.systemReferences)
		ctx.notifyChanged()
	}

	/** A preference stored in [LibraryPreferences] (desktop: `libraryPreferencesProvider`). */
	private class Preference(
		val key: String,
		val labelKey: String,
		val min: Int? = null,
		val max: Int? = null,
		val choices: List<Pair<String, String>>? = null,
	) {
		fun describe(preferences: LibraryPreferences): JsonObject {
			val label = Translations.getString(labelKey)
			val type = if (choices != null) "choice" else "integer"
			val value: Any? = try {
				if (choices != null) preferences.getString(key) else preferences.getInt(key)
			} catch (_: Throwable) {
				null
			}
			val choiceList = choices?.map { (id, text) -> jObj { "id" to id; "label" to text } }
			return jObj {
				"key" to key
				"label" to label
				"type" to type
				putAny("value", value)
				"min" to min
				"max" to max
				"choices" to choiceList?.let { jArr(it) }
			}
		}

		fun set(preferences: LibraryPreferences, value: Any?) {
			if (choices != null) {
				val id = value as String
				require(choices.any { it.first == id })
				preferences.set(key, id)
			} else {
				val number = (value as Number).toInt()
				require((min == null || number >= min) && (max == null || number <= max)) { "$number is out of range" }
				preferences.set(key, number)
			}
		}
	}

	companion object {
		const val EXPORT_FORMAT = "antares-library"

		private val PREFERENCES by lazy {
			listOf(
				Preference(CurrentDefaultPropagationDelay.PROP_DEFAULT_PROPAGATION_DELAY, "antares.preference.defaultPropagationDelay", 1, 1_000_000),
				Preference(
					UndefinedGateInputBehavior.PROP_UNDEFINED_GATE_INPUT_BEHAVIOR,
					"antares.preference.undefinedGateInputBehavior.name",
					choices = UndefinedGateInputBehavior.entries.map { it.customName to it.toString() },
				),
				Preference(CurrentSwitchPropagationDelay.PROP_DEFAULT_DELAY, "antares.preference.SwitchPropDelay", 0, 1_000_000),
				Preference(InconsistentNetError.PROP_ALLOWED_DURATION, "graph.preferences.InconsistentNetError.allowedDuration", 0, 1_000_000),
			)
		}
	}
}

/** Makes the analog components available in [library] (a project or user library); they aren't used by default. */
internal fun useAnalogComponents(library: Library) {
	io.antarescircuit.antares.AntaresApplication.ANALOG_LIBRARY_IDS.map { io.antarescircuit.jabbah.base.UUID(it) }
		.filter { !library.expandedImports.contains(it) }
		.forEach { library.libraryService.addImport(library, it) }
}

/** The pins of the circuit in circuit file [xml] (from its symbol): number, name, bit width and direction. */
internal fun pinsOf(xml: String?): Set<String> {
	val container = xml?.indexOf("<container>")?.takeIf { it >= 0 } ?: return emptySet()
	fun attribute(tag: String, name: String) = Regex("\\b$name='([^']*)'").find(tag)?.groupValues?.get(1)
	return Regex("<\\w*ubCircuitPort\\b[^>]*>").findAll(xml, container).map { match ->
		listOf("portId", "name", "bitWidth", "type").joinToString("|") { attribute(match.value, it).orEmpty() }
	}.toSet()
}
