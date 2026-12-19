package io.antarescircuit.antares.web

import io.antarescircuit.antares.AntaresApplication
import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.SnapResult
import io.antarescircuit.jabbah.base.Language
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModuleJs
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.richtext.RichText
import io.antarescircuit.jabbah.draw.view.CanvasJs
import io.antarescircuit.jabbah.draw.view.DragTargetHandler
import io.antarescircuit.jabbah.draw.view.WebDragEvent
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.module.EditModule
import io.antarescircuit.jabbah.edit.auth.UserIdentity
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.library.*
import io.antarescircuit.jabbah.graph.model.image.ImageLibraryElement
import io.antarescircuit.jabbah.graph.project.Project
import io.antarescircuit.jabbah.graph.project.ProjectModule
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.io.TreeXmlReader
import io.antarescircuit.jabbah.io.StorableCloner
import io.antarescircuit.jabbah.io.StoreXmlReader
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Library-related operations of the web editor: the component palette, placing components,
 * and managing projects and their circuits.
 */
internal class WebLibrary(
	internal val store: WebFileStore,
	private val localUser: UserIdentity,
) {
	private val holder get() = LibraryModule.libraryHolder

	/** Names of user libraries, also of missing ones. */
	internal val known = WebKnownLibraries(store)

	/**
	 * Library elements of the palette and project, by key. Filled by every [palette] and [items] call, and emptied when
	 * another project opens, so that it doesn't keep closed projects in memory.
	 */
	private val elements = mutableMapOf<String, LibraryElement>()

	private fun keyOf(library: Library, element: LibraryElement): String = when (element) {
		is BaseLibraryElement -> "${library.uuid.id}|base:${element.id}"
		is ContainerLibraryElement -> "${library.uuid.id}|circuit:${element.uuid.id}"
		is ImageLibraryElement -> "${library.uuid.id}|image:${element.storable.uuid.id}"
		else -> "${library.uuid.id}|${element.name.value}"
	}

	/** Returns the key of [element] of [library] and makes it available to [element]. */
	internal fun keyFor(library: Library, element: LibraryElement): String = keyOf(library, element).also { elements[it] = element }

	private fun plainName(item: LibraryItem): String = displayName(item.name.value)

	/**
	 * The English name of [item] if the UI shows another one, so that the palette search finds components by their
	 * English names too (as in most tutorials), or `null`.
	 */
	private fun englishName(item: LibraryItem): String? {
		if (System.currentLanguage() == Language.English) return null
		val text = when (item) {
			is BaseLibraryElement -> LibraryModule.baseLibraryElementRepository.getTranslationKey(item.id)
				?.let { (BaseModuleJs.translationService as? StaticTranslationServiceJs)?.englishString("$it.name") }
			else -> item.name.getOptionalTranslation(Language.English)
		} ?: return null
		return displayName(text).takeIf { it.isNotBlank() && it != plainName(item) }
	}

	/** ---- Palette */

	/** The palette of the last [palette] call, kept until libraries change, because the UI re-reads it after every change. */
	private var paletteJson: String? = null

	/** Rebuilds the palette on the next [palette] call if [event] changes libraries, their items or the open project. */
	fun handleEvent(event: Any) {
		when (event) {
			is LibraryItemAddedEvent, is LibraryItemRemovedEvent, is LibraryItemUpdatedEvent, is LibraryItemMovedEvent,
			is LibraryStoredEvent, is LibraryDeletedEvent, is LibraryRenamedEvent, is LibraryCreatedEvent,
			is LibraryPropertiesEvent, is LibraryImportsEvent, is LibraryImportRemovedEvent,
				-> paletteJson = null
			is CurrentLibraryEvent -> {
				paletteJson = null
				elements.clear()
			}
		}
	}

	fun palette(): String = paletteJson ?: buildPalette().also { paletteJson = it }

	private fun buildPalette(): String {
		val project = holder.l ?: return "[]"
		val libraries = project.expandedImports.libraries.filter { it.uuid != project.uuid }
		return toJson(libraries.mapNotNull { lib -> node(lib, lib) })
	}

	private fun node(library: Library, item: LibraryItem): JsonObject? = when (item) {
		is LibraryDirectory -> {
			val children = item.getItems().mapNotNull { node(library, it) }
			if (children.isEmpty()) null else jObj {
				"kind" to "folder"
				"name" to plainName(item)
				englishName(item)?.let { "en" to it }
				"children" to jArr(children)
			}
		}
		is LibraryElement -> {
			val key = keyOf(library, item)
			elements[key] = item
			jObj {
				"kind" to (if (item is ContainerLibraryElement) "circuit" else "component")
				"key" to key
				"name" to plainName(item)
				englishName(item)?.let { "en" to it }
				"type" to item.graphType.toString()
			}
		}
		else -> null
	}

	/** Returns the [LibraryElement] for a palette or project circuit [key]. */
	fun element(key: String): LibraryElement? = elements[key]

	fun info(key: String): String {
		val element = element(key) ?: return "null"
		val description = when (element) {
			is ContainerLibraryElement -> try {
				element.library?.libraryService?.getMetaGraph(element.library!!, element)?.graph?.model?.description?.value
			} catch (_: Throwable) {
				null
			}
			else -> null
		}
		return toJson(jObj {
			"name" to plainName(element)
			"description" to (description?.let { RichText.stripToPlainText(it) } ?: "")
		})
	}

	/**
	 * Checks whether [element] can be placed into the circuit edited by [editor],
	 * like the desktop does for drag and drop. Returns an error message, or `null` if it can be placed.
	 */
	fun checkPlaceable(element: LibraryElement, editor: Editor): String? {
		val graph = (editor.drawing as GraphView).graph ?: return null
		graph.type.checkImport(element)?.let { return it }
		if (element is ContainerLibraryElement) {
			if (element.uuid == graph.uuid || holder.graphContainsRecursively(element.uuid, graph.uuid)) {
				return Translations.getString("graph.cycleError.msg")
			}
			val target = holder.getContainingLibrary(graph.uuid)
			val source = element.library
			if (target != null && source != null && !target.expandedImports.contains(source.uuid)) {
				return Translations.getString("graph.dependencyError.msg")
			}
		}
		return null
	}

	/**
	 * Lets [canvas] accept palette items dragged from the web application, showing a live preview while dragging.
	 * The web application sets the HTML drag data type `application/x-antares-component` to the item key.
	 */
	fun bindDropTarget(canvas: CanvasJs, editor: () -> Editor, canPlace: () -> Boolean) {
		canvas.dragTargetHandler = object : DragTargetHandler() {
			private var key: String? = null
			private var component: GraphElementView<*>? = null

			/** From the dragged component's location to its center: the pointer holds it by its center. */
			private var grabOffset = Point2D.ZERO

			private fun pointerModel(e: Editor, viewLocation: Point2D): Point2D =
				e.view.viewToModel(viewLocation).subtract(grabOffset)

            private fun currentKey(event: WebDragEvent): String? =
                DragTargetHandler.dataTransferTypes(event).firstOrNull { it.startsWith(DRAG_TYPE_PREFIX) }
                    ?.removePrefix(DRAG_TYPE_PREFIX)
                    ?.let { decodeKey(it) }

            private fun snapModel(e: Editor, viewLocation: Point2D): Point2D {
                val p = pointerModel(e, viewLocation)
                if (!e.snapManager.snapEnabled) return p
                val r = SnapResult()
                e.view.grid.snap(p.x, p.y, r)
                return p.add(r.dx, r.dy)
            }

            override fun onDragEnter(event: WebDragEvent, viewLocation: Point2D) = onDragOver(event, viewLocation)

            override fun onDragOver(event: WebDragEvent, viewLocation: Point2D) {
                val newKey = currentKey(event) ?: return
                if (!canPlace()) return
                event.preventDefault()
                val e = editor()
                val created = newKey != key || component == null
                if (created) {
                    key = newKey
                    val element = element(newKey) ?: return
                    if (checkPlaceable(element, e) != null) {
                        component = null
                        return
                    }
                    component = try {
                        element.getNewInstance<io.antarescircuit.jabbah.graph.model.GraphElement>().also {
                            EditModule.drawingAppService.customizeAddedComponent(it, e.view.drawing)
                        }
                    } catch (t: Throwable) {
                        null
                    }
                    grabOffset = Point2D.ZERO
                }
                component?.let {
                    if (created) {
                        // Initialize at a grid-snapped point, then run a drag step so snap-to-port and AutoConnector highlights activate immediately
                        e.dragManager.setDropComponent(it, snapModel(e, viewLocation))
                        // Measured once placed and validated
                        grabOffset = it.boundingBox.center.subtract(it.location)
                    }
                    e.dragManager.setDropComponent(it, pointerModel(e, viewLocation))
                }
            }

            override fun onDragLeave(event: WebDragEvent) {
                reset()
            }

            override fun onDrop(event: WebDragEvent, viewLocation: Point2D) {
				val k = currentKey(event)
				val dropped = component
				val e = editor()
				if (k != null && canPlace() && dropped != null) {
					e.dragManager.setDropComponent(dropped, pointerModel(e, viewLocation))
				}
				val droppedLocation = dropped?.location
				reset()
				if (k == null || !canPlace()) return
				event.preventDefault()
				val element = element(k) ?: return
				checkPlaceable(element, e)?.let {
					throw IllegalArgumentException(it)
				}
				val location = droppedLocation ?: snapModel(e, viewLocation)
				val rotation = if (dropped?.useRotation == true) dropped.rotation else Rotation.R0
				GraphViewModule.graphViewAppService.addGraphElementViewFromLibrary(element, location, rotation, e)
				canvas.requestViewFocus()
			}

			private fun reset() {
				if (component != null) {
					editor().dragManager.setDropComponent(null, null)
				}
				component = null
				key = null
			}
		}
	}

	/** ---- Projects */

	fun projects(): String {
		val entries = ProjectModule.projectManagementService.getProjectDirectoryEntries()
		return toJson(entries.sortedBy { it.name.value.lowercase() }.map { entry ->
			jObj {
				"uuid" to entry.uuid.id
				"name" to entry.name.value
			}
		})
	}

	fun createProject(name: String): Project {
		val metaGraph = MetaGraph.create(TranslatableText(Translations.getString("graph.name.unknown")), AntaresGraphTypes.Digital)
		return ProjectModule.projectManagementService.create(
			LibraryProperties(TranslatableText(name.trim()), importUuid = AntaresApplication.DEF_LIBRARY_UUID),
			metaGraph
		)
	}

	fun renameProject(uuid: UUID, name: String) {
		val open = holder.l as? Project
		if (open?.uuid == uuid) {
			ProjectModule.projectManagementService.update(LibraryProperties.ofLibrary(open).copy(name = TranslatableText(name.trim())))
		} else {
			val project = ProjectModule.projectManagementService.load(LibraryIdentification(uuid, localUser))
			project.libraryService.renameLibrary(project, TranslatableText(name.trim()))
			ProjectModule.projectDictionaryService.rename(project, TranslatableText(name.trim()))
		}
	}

	fun deleteProject(uuid: UUID) {
		val prefix = "${WebPersistence.PROJECTS}/${uuid.id}/"
		ProjectModule.projectDictionaryService.remove(uuid)
		filesOf(prefix).forEach { store.remove(it) }
	}

	/** Lists the paths of all known files below [prefix], based on the library's circuits and images. */
	internal fun filesOf(prefix: String): List<String> {
		val xml = store.read("${prefix}library.xml") ?: return emptyList()
		val library = StoreXmlReader(TreeXmlReader(xml)).readStorable() as Library
		return fileNamesOf(library).map { "$prefix$it" } + "${prefix}library.xml"
	}

	/** Names of the files of all circuits (`<uuid>.cir`) and images (`<uuid>.<extension>`) in [directory]. */
	internal fun fileNamesOf(directory: LibraryDirectory): List<String> =
		directory.getItems().flatMap {
			when (it) {
				is ContainerLibraryElement -> listOf("${it.uuid.id}.cir")
				is ImageLibraryElement -> listOf(WebLibraryPersistenceService.imageFileName(it.storable.uuid, it.storable.imageType))
				is LibraryDirectory -> fileNamesOf(it)
				else -> emptyList()
			}
		}

	/**
	 * Names of the files with the stored contents of non-volatile parts (see [WebNonVolatileService]) of the circuits in
	 * [library]. They are copied along with the project or library in the browser, e.g. to undo deleting it, but not
	 * exported to files, like on the desktop.
	 */
	internal fun dataFileNamesOf(library: Library): List<String> =
		library.allLocalItems { it is ContainerLibraryElement }.map { "${(it as ContainerLibraryElement).uuid.id}${WebNonVolatileService.EXTENSION}" }

	/**
	 * Exports the stored project [uuid] with all its files as JSON (the open project must be saved first), with the
	 * stored contents of its non-volatile parts if [withData] (for copies within the browser, not for files).
	 * The names of the user libraries it uses go along in [WebKnownLibraries.EXPORT_FILE].
	 */
	fun exportProject(uuid: UUID, withData: Boolean = false): String {
		val prefix = "${WebPersistence.PROJECTS}/${uuid.id}/"
		val xml = store.read("${prefix}library.xml") ?: throw IllegalArgumentException("Unknown project ${uuid.id}")
		val project = StoreXmlReader(TreeXmlReader(xml)).readStorable() as Library
		val libraries = userLibrariesOf(project)
		val files = jObj {
			filesOf(prefix).forEach { path -> set(path.removePrefix(prefix), store.read(path)) }
			if (withData) dataFileNamesOf(project).forEach { name -> store.read("$prefix$name")?.let { set(name, it) } }
			if (libraries.isNotEmpty()) set(WebKnownLibraries.EXPORT_FILE, toJson(known.forExport(libraries)))
		}
		return toJson(jObj {
			"format" to EXPORT_FORMAT
			"version" to 1
			"uuid" to uuid.id
			"name" to project.name.value
			"files" to files
		})
	}

	/**
	 * Imports a project exported by [exportProject]. An existing project with the same UUID is replaced; the optional
	 * `rename` field names the imported project. Throws [ImportException] if the file can't be imported.
	 */
	fun importProject(json: String): String {
		val data = try {
			parseJson(json).jsonObject
		} catch (_: Exception) {
			null
		}
		if (data?.get("format")?.jsonPrimitive?.contentOrNull != EXPORT_FORMAT) throw ImportException(Translations.getString("web.import.invalid"))
		val files = data["files"] as? JsonObject ?: throw ImportException(Translations.getString("web.import.invalid"))
		val id = data["uuid"]?.jsonPrimitive?.contentOrNull ?: throw ImportException(Translations.getString("web.import.invalid"))
		if (!UUID_PATTERN.matches(id)) throw ImportException(Translations.getString("web.import.invalidId"))
		val uuid = UUID(id)
		if (LibraryModule.systemLibraryDictionaryService.contains(uuid) || LibraryModule.userLibraryDictionaryService.contains(uuid)) {
			throw ImportException(Translations.getString("web.import.libraryId"))
		}
		val rename = data["rename"]?.jsonPrimitive?.contentOrNull
		return addProject(uuid, rename, complete = true) { name -> files[name]?.jsonPrimitive?.contentOrNull }
	}

	/**
	 * The UUIDs of the user libraries that [library] imports directly, remembering those in this browser (see
	 * [WebKnownLibraries]) as they are now.
	 */
	private fun userLibrariesOf(library: Library): List<String> {
		val users = LibraryModule.userLibraryDictionaryService
		return library.importedLibraryIds.filter { !LibraryModule.systemLibraryDictionaryService.contains(it) }.onEach { id ->
			if (users.contains(id)) runCatching { LibraryModule.libraryManagementService.loadLibrary(LibraryIdentification(id, localUser)) }
				.getOrNull()?.let { known.remember(it) }
		}.map { it.id }
	}

	/** Imports the sample project [uuid] (whose files the web application has put into the store below `samples/`). */
	fun importSample(uuid: UUID): String {
		if (ProjectModule.projectDictionaryService.contains(uuid)) {
			return uuid.id
		}
		return addProject(uuid) { name -> store.read("samples/${uuid.id}/$name") }
	}

	/** Copies the stored project [uuid] with all its files as new project [name]; returns the copy's UUID. */
	fun duplicateProject(uuid: UUID, name: String): String {
		val prefix = "${WebPersistence.PROJECTS}/${uuid.id}/"
		return addProject(io.antarescircuit.jabbah.base.System.createUUID(), name.trim()) { file -> store.read("$prefix$file") }
	}

	/**
	 * Stores the project read by [read] as project [uuid] (named [name] if set), replacing a project with this UUID.
	 * If [complete] is set, all files of the project must be there.
	 */
	private fun addProject(uuid: UUID, name: String? = null, complete: Boolean = false, read: (name: String) -> String?): String {
		val prefix = "${WebPersistence.PROJECTS}/${uuid.id}/"
		val libraryXml = read("library.xml") ?: throw ImportException(Translations.getString("web.import.invalid"))
		val library = try {
			StoreXmlReader(TreeXmlReader(libraryXml)).readStorable() as? Project
		} catch (e: Exception) {
			throw ImportException(Translations.getString("web.import.damaged", e.message ?: e.toString()))
		} ?: throw ImportException(Translations.getString("web.import.invalid"))
		val fileNames = fileNamesOf(library)
		// The names of the libraries it uses, from an exported project
		if (complete) jsonObjectOrNull(read(WebKnownLibraries.EXPORT_FILE))?.let { known.merge(it) }
		if (complete) {
			val missing = fileNames.count { read(it) == null }
			if (missing > 0) {
				throw ImportException(
					if (missing == 1) Translations.getString("web.import.missingOne") else Translations.getString("web.import.missing", missing)
				)
			}
		}
		library.uuid = uuid
		if (name != null) library.name = io.antarescircuit.jabbah.edit.model.text.description.Name(TranslatableText(name))

		// Files of a replaced project that the new version doesn't have are removed after the new ones are written. The
		// replaced project stays listed until then, so that a failure on the way doesn't make it disappear
		val exists = ProjectModule.projectDictionaryService.contains(uuid)
		val replaced = if (exists) filesOf(prefix) else emptyList()
		val serialized = StorableCloner.serialize(library)
		(fileNames + dataFileNamesOf(library)).forEach { file ->
			read(file)?.let { store.write("$prefix$file", it) }
		}
		store.write("${prefix}library.xml", serialized)
		val kept = fileNames.map { "$prefix$it" }.toSet() + "${prefix}library.xml"
		replaced.filter { it !in kept }.forEach { store.remove(it) }
		if (exists) ProjectModule.projectDictionaryService.remove(uuid)
		ProjectModule.projectDictionaryService.add(library)
		return uuid.id
	}

	/** ---- Circuits */

	/** Returns all items of [project] (or library; circuits, truth tables, …) as JSON tree; [current] is the UUID of the open item. */
	fun items(project: Library?, current: String?): String {
		project ?: return "null"
		return toJson(itemNodes(project, project, current))
	}

	private fun itemNodes(project: Library, directory: LibraryDirectory, current: String?): List<JsonObject> =
		directory.getItems().mapNotNull { item ->
			val kind = WebItemKinds.kindOf(item)
			when {
				item is LibraryDirectory -> jObj {
					"kind" to "folder"
					"name" to plainName(item)
					"children" to jArr(itemNodes(project, item, current))
				}
				kind != null -> {
					val uuid = WebItemKinds.uuidOf(item)
					val key = if (item is LibraryElement) keyOf(project, item).also { elements[it] = item } else null
					val type = (item as? ContainerLibraryElement)?.graphType?.toString()
					val isDefault = item is ContainerLibraryElement && project.defaultElementUUID == item.uuid
					val name = plainName(item)
					jObj {
						"kind" to kind
						"key" to key
						"uuid" to uuid
						"name" to name
						"type" to type
						"isDefault" to isDefault
						"isOpen" to (uuid == current)
					}
				}
				else -> null
			}
		}

	/** Finds the item of the open project with the specified UUID. */
	fun item(uuid: String): LibraryItem? = holder.l?.let { findItem(it, uuid) }

	private fun findItem(directory: LibraryDirectory, uuid: String): LibraryItem? {
		for (item in directory.getItems()) {
			if (WebItemKinds.uuidOf(item) == uuid) return item
			if (item is LibraryDirectory) findItem(item, uuid)?.let { return it }
		}
		return null
	}

	companion object {
		const val EXPORT_FORMAT = "antares-project"
		private val UUID_PATTERN = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
		const val DRAG_TYPE_PREFIX = "application/x-antares-"

		/** HTML drag data types are lower-cased, so keys are hex-encoded into the type name. */
		fun decodeKey(encoded: String): String =
			encoded.chunked(2).map { it.toInt(16).toChar() }.joinToString("")
	}
}

/** A project or library file that can't be imported; the message explains why, for the user. */
class ImportException(message: String) : IllegalArgumentException(message)
