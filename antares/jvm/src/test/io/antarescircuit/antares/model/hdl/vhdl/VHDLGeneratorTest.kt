package io.antarescircuit.antares.model.hdl.vhdl

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.hdl.vhdl.HDLException
import io.antarescircuit.antares.hdl.vhdl.VHDLGenerator
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.view.gate.LogicGateView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class VHDLGeneratorTest : AbstractVHDLTest() {

	@Test
	fun shouldRename() {
		VHDLGenerator(testParams()).generateHDL(
			printer,
			TestCircuitBuilder("test").buildNOP(outputName = "out").graph as DigitalGraph)

		assertEquals("""
			library ieee;
			use ieee.std_logic_1164.all;
			use ieee.numeric_std.all;

			-- test
			entity test is
			  port (
			    I: in std_logic;
			    p_out: out std_logic);
			end test;

			architecture Behavioral of test is
			begin
			  p_out <= I;
			end Behavioral;
			
		""".trimIndent(), printer.toString())
	}

	@Test
	fun shouldRejectNamesDifferingOnlyInCase() {
		val builder = TestCircuitBuilder("test")
		builder.connect(builder.addInput("a"), builder.addOutput("A"))

		assertFailsWith(HDLException::class) {
			VHDLGenerator(testParams()).generateHDL(printer, builder.graph as DigitalGraph)
		}
	}

	@Test
	fun shouldLocateUnconnectedInput() {
		val builder = TestCircuitBuilder("test")
		val and = builder.addVerticeView(LogicGateView.andGateView())
		builder.connect(builder.addInput("A"), and, and.vertice.getInput(1))
		builder.connect(and, builder.addOutput("Y"))

		val e = assertFailsWith(HDLException::class) {
			VHDLGenerator(testParams()).generateHDL(printer, builder.graph as DigitalGraph)
		}
		assertSame<Any?>(and.vertice, e.element)
		assertSame<Any?>(builder.graph, e.circuit)
	}
}
