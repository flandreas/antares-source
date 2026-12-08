package io.antarescircuit.antares.view.synthesis

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.testcase.MatchedValue
import io.antarescircuit.antares.model.testcase.TestcaseCircuitRunner
import io.antarescircuit.antares.model.testcase.Value
import io.antarescircuit.antares.model.truthtable.TruthTable
import io.antarescircuit.antares.view.flipflop.DFlipFlopView
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.MetaGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SequentialGateCircuitSynthesisTest {

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldBuildAndClockBuiltInFlipFlopsForAllGateTypes() {
        val truthTable = TruthTable(
            inputColumnNames = listOf("Z0", "Z1", "Z2", "A"),
            outputColumnNames = listOf("N0", "N1", "N2", "Y0", "Y1", "Y2"),
            stateColumnCount = 3,
        )
        for (row in 0 until truthTable.rowsCount) {
            val z0 = truthTable.getValue(row, 0)
            val a = truthTable.getValue(row, 3)
            // Exercise a direct input, a gate output, and a constant as flip-flop inputs.
            truthTable.setValue(row, 4, a)
            truthTable.setValue(row, 5, if (z0 == Bit.True && a == Bit.True) Bit.True else Bit.False)
            truthTable.setValue(row, 6, Bit.True)
            for (state in 0..2) {
                truthTable.setValue(row, 7 + state, truthTable.getValue(row, state))
            }
        }

        for (type in CircuitSynthesisType.entries.filter { it.supportFSM }) {
            for (twoInputGatesOnly in listOf(false, true)) {
                val metaGraph = MetaGraph.create(TranslatableText("Test"), AntaresGraphTypes.Digital)
                type.build(truthTable, twoInputGatesOnly, metaGraph.graph)
                assertWiring(metaGraph)
                assertStateUpdates(metaGraph.graph.model as DigitalGraph)
            }
        }
    }

    private fun assertWiring(metaGraph: MetaGraph) {
        val graphView = metaGraph.graph.graphView
        val circuit = metaGraph.graph.model as DigitalGraph
        val clockNet = circuit.getGraphInput<DigitalSignal>("CLK")!!.getOutput<DigitalSignal>().net
        assertNotNull(clockNet)
        val flipFlops = graphView.getVerticeViews().filterIsInstance<DFlipFlopView>()
        assertEquals(3, flipFlops.size)

        for (flipFlop in flipFlops) {
            assertTrue(flipFlop.model.dataInput.isConnected)
            assertTrue(flipFlop.model.qOutput.isConnected)
            assertFalse(flipFlop.model.qNegOutput.isConnected)
            assertSame(clockNet, flipFlop.model.triggerInput.net)

            val clockPoint = flipFlop.getPortConnectionPoint(flipFlop.model.triggerInput)
            assertEquals(flipFlop.location.y + flipFlop.bounds.centerY, clockPoint.y)
            val clockEdge = graphView.getEdgeViews().single {
                it.destination?.port === flipFlop.model.triggerInput
            }
            assertEquals(clockPoint, clockEdge.polyline.getLastPoint())
            assertTrue(clockEdge.polyline.getPointList().all { it.y == clockPoint.y })

            val dataEdge = graphView.getEdgeViews().single {
                it.destination?.port === flipFlop.model.dataInput
            }
            assertEquals(flipFlop.getPortConnectionPoint(flipFlop.model.dataInput), dataEdge.polyline.getLastPoint())
        }
    }

    private fun assertStateUpdates(circuit: DigitalGraph) {
        val runner = TestcaseCircuitRunner("Synthesized state registers", """
            A CLK Y0 Y1 Y2
            run {
                0 0   0  0  0
                1 0   0  0  0
                1 1   1  0  1
                0 1   1  0  1
                0 0   1  0  1
                1 0   1  0  1
                1 1   1  1  1
                0 0   1  1  1
                0 1   0  0  1
            }
        """.trimIndent(), circuit)
        try {
            val result = runner.run()
            assertNull(result.errorMessage)
            assertEquals(9, result.collector.size)
            for (vector in result.collector) {
                for (column in 2..4) {
                    val actual = assertIs<MatchedValue>(vector.getValue(column))
                    assertEquals(Value.State.PASSED, actual.state, "${vector.description}, ${result.names[column]}")
                }
            }
        } finally {
            runner.dispose()
        }
    }
}
