package io.antarescircuit.antares.model.flipflop.t

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.flipflop.TFlipFlop
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TFlipFlopExecutionTest {

    private val signalHandler = mock<SignalHandler>(MockMode.autofill)

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldUseSampledToggleInputAndCurrentStateForQueuedEdges() {
        val flipFlop = TFlipFlop()
        flipFlop.executionInitialize(signalHandler)
        for (input in listOf(flipFlop.tInput, flipFlop.triggerInput, flipFlop.presetInput, flipFlop.clearInput)) {
            input.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        }
        flipFlop.executionStart(signalHandler)

        // Queue toggle, hold, toggle while Q is still zero, then release T before calculation.
        val cycles = listOf(true, false, true).map { toggle ->
            flipFlop.tInput.setIncomingSignal(DigitalSignalFactory.of(toggle), signalHandler)
            flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
            val activeEdge = flipFlop.createActorData(flipFlop.triggerInput)
            flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
            val oppositeEdge = flipFlop.createActorData(flipFlop.triggerInput)
            activeEdge to oppositeEdge
        }
        flipFlop.tInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)

        for ((cycle, state) in cycles.zip(listOf(true, true, false))) {
            flipFlop.act(signalHandler, cycle.first)
            assertEquals(DigitalSignalFactory.of(state), flipFlop.qOutput.getOutgoingSignal(), "Q")
            assertEquals(DigitalSignalFactory.of(!state), flipFlop.qNegOutput.getOutgoingSignal(), "!Q")
            flipFlop.act(signalHandler, cycle.second)
        }
    }
}
