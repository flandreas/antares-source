package io.antarescircuit.jabbah.graph.model.vertice

import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.GraphPort
import io.antarescircuit.jabbah.graph.model.PortType

/**
 * Utility for dealing with names of [GraphPort]s.
 */
object GraphPortName {

	// Match line breaks too, without DOT_MATCHES_ALL, which is unavailable on JavaScript.
	private val STRUCTURE_REGEX = "^([\\s\\S]*?)(\\d*)$".toRegex()

	fun defaultName(name: String?, portType: PortType): String {
		if (StringUtils.isNotEmpty(name)) {
			return name!!
		}
		return when (portType) {
			PortType.INPUT -> "I1"
			PortType.OUTPUT -> "O1"
			PortType.INOUT -> "IO1"
		}
	}

	fun createPastedName(name: String, graph: Graph): String =
		createUniqueName(name) { isTaken(it, graph) }

	/**
	 * Returns [name] unless [isTaken], otherwise the next free name with the same stem:
	 * a trailing number is counted up ("A3" -> "A4"), a name without one gets a number appended ("Clk" -> "Clk2").
	 */
	fun createUniqueName(name: String, isTaken: (String) -> Boolean): String {
		if (!isTaken(name)) {
			return name
		}
		val structure = createStructure(name)
        var count = structure.effectiveNumber
		var newName: String
		do {
			count++
			newName = "${structure.text}$count"
		} while (isTaken(newName))
		return newName
	}

    // A bare name counts as the first one, e.g. "I" is followed by "I2".
    private val GraphPortNameStructure.effectiveNumber: Int
        get() = if (number < 0) 1 else number

    /**
     * Shift each conflicting group by a common offset, e.g. duplicating I and I2 yields I3 and I4.
     * Plan all names before changing ports, since the clipboard graph also enforces uniqueness.
     */
    fun renumberPasted(graphPorts: List<GraphPort<*>>, graph: Graph) {
        if (graphPorts.isEmpty()) return

        val existing = graph.graphPorts.mapNotNull { it.name }.toSet()
        val reserved = graphPorts.mapNotNull { it.name }.toMutableSet()
        val changes = mutableListOf<Pair<GraphPort<*>, String>>()
        fun isTaken(name: String) = name in existing || graph.parameterDefinitions.contains(name)

        val groups = graphPorts.mapNotNull { port -> port.name?.let { port to createStructure(it) } }
            .groupBy { (_, structure) -> structure.text }
        val existingByStem = existing.map { createStructure(it) }.groupBy { it.text }
        for ((stem, group) in groups) {
            if (group.none { (port, _) -> isTaken(port.name!!) }) continue

            // Rename larger suffixes first to free names needed by smaller ones.
            val ordered = group.sortedByDescending { it.second.effectiveNumber }
            val maxExisting = existingByStem[stem]?.maxOfOrNull { it.effectiveNumber }
            // A lone bare name keeps the first free suffix, even when there are gaps.
            if (maxExisting != null && group.any { it.second.number >= 0 }) {
                val delta = maxExisting - ordered.last().second.effectiveNumber + 1
                val shifted = ordered.map { (port, structure) -> port to "$stem${structure.effectiveNumber + delta}" }
                val names = shifted.map { it.second }.toSet()
                if (delta > 0 && names.size == group.size && names.none { isTaken(it) }) {
                    changes.addAll(shifted)
                    reserved.addAll(names)
                    continue
                }
            }

            // A common shift can collide with a parameter or map both I and I1 to the same name.
            for ((port, _) in ordered) {
                val original = port.name!!
                if (!isTaken(original)) continue
                val name = createUniqueName(original) { isTaken(it) || it in reserved }
                reserved.add(name)
                changes.add(port to name)
            }
        }
        changes.forEach { (port, name) -> port.name = name }
    }

	/** Splits [name] into its text and its trailing number, which is -1 if there is none. */
	fun createStructure(name: String): GraphPortNameStructure {
		val result = STRUCTURE_REGEX.matchEntire(name)!!
		return result.groupValues[2].toIntOrNull()
			?.let { GraphPortNameStructure(result.groupValues[1], it) }
			?: GraphPortNameStructure(name, -1)
	}

	/** Returns `true` if [name] is used by a [GraphPort] or a parameter of [graph]. */
	private fun isTaken(name: String, graph: Graph): Boolean =
		graph.graphPorts.any { it.name == name } || graph.parameterDefinitions.contains(name)
}

data class GraphPortNameStructure(
	val text: String,
	val number: Int,
)
