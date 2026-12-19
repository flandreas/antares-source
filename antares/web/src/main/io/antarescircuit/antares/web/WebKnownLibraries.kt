package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.graph.library.ContainerLibraryElement
import io.antarescircuit.jabbah.graph.library.Library
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * What this browser knows about user libraries, also once they are gone: their names, the file they were last
 * imported from or exported to, and the names of their circuits. Project files store only the UUIDs of the libraries
 * they use, so this is what names a missing library (and its parts) when a project was shared without it. Exported
 * projects carry the entries of their libraries (see [forExport]), which importing them adds here ([merge]).
 *
 * Stored as `user/libraries.json`: `{"<uuid>": {"name": …, "file": …, "circuits": {"<uuid>": "<name>"}}}`.
 */
internal class WebKnownLibraries(private val store: WebFileStore) {

	class Known(val name: String?, val file: String?, val circuits: Map<String, String>)

	private fun all(): JsonObject = jsonObjectOrNull(store.read(PATH)) ?: JsonObject(emptyMap())

	private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

	private fun known(entry: JsonObject?): Known? = entry?.let { e ->
		val circuits = (e["circuits"] as? JsonObject)?.mapNotNull { (uuid, name) ->
			(name as? JsonPrimitive)?.contentOrNull?.let { uuid to it }
		}?.toMap().orEmpty()
		Known(e.string("name"), e.string("file"), circuits)
	}

	fun get(uuid: String): Known? = known(all()[uuid] as? JsonObject)

	/** The library and name of circuit [uuid], if a known library has it. */
	fun circuit(uuid: String): Pair<Known, String>? =
		all().values.firstNotNullOfOrNull { e -> known(e as? JsonObject)?.let { k -> k.circuits[uuid]?.let { k to it } } }

	/**
	 * Remembers library [library] as it is now, and that it was imported from or exported to [file] if set. The names
	 * of circuits it no longer has are kept, so that parts using them can still be named.
	 */
	fun remember(library: Library, file: String? = null) {
		val circuits = library.allLocalItems { it is ContainerLibraryElement }
			.associate { (it as ContainerLibraryElement).uuid.id to displayName(it.name.value) }
		update(library.uuid.id, Known(displayName(library.name.value), file, circuits), overwrite = true)
	}

	/** Adds the entries of an imported project's [entries] (see [forExport]), keeping what is known here already. */
	fun merge(entries: JsonObject) {
		entries.forEach { (uuid, entry) -> known(entry as? JsonObject)?.let { update(uuid, it, overwrite = false) } }
	}

	/** The entries of libraries [uuids] (that are known) for an exported project. */
	fun forExport(uuids: List<String>): JsonObject {
		val all = all()
		return JsonObject(uuids.mapNotNull { uuid -> (all[uuid] as? JsonObject)?.let { uuid to it } }.toMap())
	}

	private fun update(uuid: String, new: Known, overwrite: Boolean) {
		val all = all()
		val old = known(all[uuid] as? JsonObject)
		fun pick(old: String?, new: String?) = if (overwrite) new ?: old else old ?: new
		val circuits = if (overwrite) old?.circuits.orEmpty() + new.circuits else new.circuits + old?.circuits.orEmpty()
		val entry = jObj {
			pick(old?.name, new.name)?.let { "name" to it }
			pick(old?.file, new.file)?.let { "file" to it }
			"circuits" to JsonObject(circuits.mapValues { JsonPrimitive(it.value) })
		}
		if (all[uuid] != entry) store.write(PATH, toJson(JsonObject(all + (uuid to entry))))
	}

	companion object {
		const val PATH = "${WebPersistence.USER}/libraries.json"

		/** The file of exported projects that has the entries of their libraries (see [forExport]). */
		const val EXPORT_FILE = "libraries.json"
	}
}

/** The [JsonObject] of [value] if it is a JSON object, or null. */
internal fun jsonObjectOrNull(value: String?): JsonObject? =
	value?.let { runCatching { parseJson(it) as? JsonObject }.getOrNull() }
