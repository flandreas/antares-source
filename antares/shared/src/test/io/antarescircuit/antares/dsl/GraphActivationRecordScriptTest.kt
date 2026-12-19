package io.antarescircuit.antares.dsl

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.inout.DigitalCircuitInOutImpl
import io.antarescircuit.jabbah.base.dsl.Memory
import io.antarescircuit.jabbah.base.dsl.RuntimeError
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.graph.GraphActivationRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Scripts that read a circuit, like scenario conditions, through a [GraphActivationRecord]. */
class GraphActivationRecordScriptTest {

	init {
		AntaresTestRule.configure()
	}

	/** `Cout = 1` in a scenario condition, meant as `Cout == 1`, is a located script error, not a system error. */
	@Test
	fun shouldRejectAssigningACircuitPort() {
		val graph = DigitalGraph().apply { add(DigitalCircuitInOutImpl(name = "Cout", portType = PortType.OUTPUT)) }
		val interpreter = AntaresInterpreter(AntaresParser(AntaresLexer("Cout = 1"), null).parse(), Memory(GraphActivationRecord(graph)))

		val e = assertFailsWith<RuntimeError> { interpreter.interpret() }
		assertEquals(1, e.location.column)
		assertTrue(e.message!!.contains("Cout == 1"), e.message)
	}
}
