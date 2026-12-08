package io.antarescircuit.antares.model.flipflop

import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.inout.DigitalCircuitInOutImpl
import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.testcase.MatchedValue
import io.antarescircuit.antares.model.testcase.TestcaseCircuitRunner
import io.antarescircuit.antares.model.testcase.Value
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Exposes a configured flip-flop's ports as the inputs and outputs of an in-memory circuit.
 * Input start values default to deasserted according to each port's logic, including preset and clear.
 * [inputStartValues] can override the physical levels present during simulation initialization.
 * Scripts use the actual port names and physical signal levels, without polarity conversion.
 */
internal class FlipFlopTestCircuit(
    flipFlop: AbstractFlipFlop,
    inputStartValues: Map<String, Boolean> = emptyMap(),
) {

    private val circuit = DigitalGraph()
    private val outputNames = flipFlop.getOutputs().map { it.name!! }.toSet()

    init {
        require(inputStartValues.keys.all { flipFlop.hasInput(it) }) { "Unknown input start value" }
        circuit.add(flipFlop)
        // Propagate startup data before the startup clock so initialization tests exercise a real sample.
        val ports = flipFlop.getPorts().filter { it !== flipFlop.triggerInput } + flipFlop.triggerInput
        for (componentPort in ports) {
            val port = componentPort as DigitalPort
            val circuitPort = DigitalCircuitInOutImpl(
                name = port.name,
                portType = port.portType,
                bitWidth = port.bitWidth,
            )
            if (port.portType.isInput) {
                circuitPort.startValue = DigitalSignalFactory.of(inputStartValues[port.name] ?: port.logic.evaluate(false))
            }
            circuit.add(circuitPort)
            circuit.add(DigitalNet().apply {
                connect(port)
                connect(circuitPort.getPort<DigitalSignal>())
            })
        }
    }

    fun assertMatches(script: String) {
        val text = script.trimIndent()
        val runner = TestcaseCircuitRunner("Built-in flip-flop", text, circuit)
        try {
            val result = runner.run()
            assertNull(result.errorMessage, text)
            assertTrue(result.collector.size > 0, "The script must exercise at least one row.\n$text")
            assertEquals(
                outputNames,
                result.names.filterIndexed { column, _ -> result.isOutput[column] }.toSet(),
                "The script must check every flip-flop output.\n$text",
            )
            for (vector in result.collector) {
                for (column in result.names.indices.filter { result.isOutput[it] }) {
                    val context = "${vector.description}, output '${result.names[column]}'"
                    val actual = assertIs<MatchedValue>(vector.getValue(column), "$context was not compared.\n$text")
                    assertEquals(
                        Value.State.PASSED,
                        actual.state,
                        "$context: expected ${actual.expected}, actual $actual.\n$text",
                    )
                }
            }
        } finally {
            runner.dispose()
        }
    }
}
