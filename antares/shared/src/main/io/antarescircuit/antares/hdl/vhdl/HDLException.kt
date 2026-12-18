package io.antarescircuit.antares.hdl.vhdl

import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.jabbah.graph.model.Vertice

/**
 * An error preventing HDL export. [circuit] and [element] tell where it occurred, if known, so the user can be shown
 * the offending element.
 */
class HDLException(
	msg: String,
	val element: Vertice? = null,
	val circuit: DigitalGraph? = null,
	cause: Throwable? = null,
) : Exception(msg, cause) {

	/** This exception located in [circuit] at [element], unless it already knows its circuit (e.g. a sub-circuit's). */
	fun locatedIn(circuit: DigitalGraph, element: Vertice? = null): HDLException =
		if (this.circuit != null) this else HDLException(message ?: "", element ?: this.element, circuit, this)
}
