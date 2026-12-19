package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileService
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileStorable
import io.antarescircuit.jabbah.graph.project.Project
import io.antarescircuit.jabbah.io.StorableCloner

/**
 * Keeps the contents of non-volatile parts (e.g. RAMs with "Non-volatile" set) between simulation runs, like the
 * desktop's `NonVolatileServiceJvm`, which keeps them in the user's data directory. Here they are stored next to the
 * simulated circuit in the folder of the open project or user library (`<root>/<library>/<circuit>.nonvolatile`), so
 * they persist like the project and go when it is deleted. They are copied with the project within the browser (e.g. to
 * undo deleting it, see `WebLibrary.dataFileNamesOf`), but not exported to files, as on the desktop.
 */
class WebNonVolatileService(private val store: WebFileStore) : NonVolatileService {

	/** The stored file of the data of root circuit [uuid] in the open project or library, if one is open. */
	private fun path(uuid: UUID): String? {
		val library = LibraryModule.libraryHolder.l ?: return null
		val root = if (library is Project) WebPersistence.PROJECTS else WebPersistence.USER
		return "$root/${library.uuid.id}/${uuid.id}$EXTENSION"
	}

	/** The stored data of root circuit [uuid], as XML. */
	internal fun xml(uuid: UUID): String? = path(uuid)?.let(store.read)

	override fun load(rootMetaGraphId: UUID): NonVolatileStorable? {
		val xml = xml(rootMetaGraphId) ?: return null
		// Unreadable data starts the parts empty rather than failing the simulation
		return runCatching { StorableCloner.deserialize(xml) as? NonVolatileStorable }.getOrNull()
	}

	override fun store(rootMetaGraphId: UUID, nonVolatileStorable: NonVolatileStorable) {
		val path = path(rootMetaGraphId) ?: return
		store.write(path, StorableCloner.serialize(nonVolatileStorable))
	}

	override fun delete(rootMetaGraphId: UUID) {
		val path = path(rootMetaGraphId) ?: return
		if (store.read(path) != null) store.remove(path)
	}

	companion object {
		const val EXTENSION = ".nonvolatile"
	}
}
