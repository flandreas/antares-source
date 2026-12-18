package io.antarescircuit.antares.hdl

import io.antarescircuit.antares.hdl.HDLPort.Direction.*
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.jabbah.graph.model.Vertice

abstract class AbstractHDLNode(
	var elementName: String
) {
	/** The element this node was created for, to locate errors. */
	var source: Vertice? = null
	var sourceCircuit: DigitalGraph? = null

	private val ports = mutableListOf<HDLPort>()

	var hdlEntityName: String = elementName

	fun addPort(port: HDLPort) {
		ports.add(port)
	}

	val inputs: List<HDLPort> get() = ports.filter { it.direction == IN }

	val outputs: List<HDLPort> get() = ports.filter { it.direction == OUT }

	val inOuts: List<HDLPort> get() = ports.filter { it.direction == INOUT }

	open fun rename(renaming: HDLRenaming) {
		ports.forEach { it.rename(renaming) }
	}
}