package io.antarescircuit.antares.model.flipflop.jk

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.flipflop.JKFlipFlop
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JKFlipFlopExecutionTest {

    private val signalHandler = mock<SignalHandler>(MockMode.autofill)

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldUseSampledInputsAndCurrentStateForQueuedToggles() {
        val flipFlop = JKFlipFlop()
        flipFlop.executionInitialize(signalHandler)
        for (input in listOf(flipFlop.jInput, flipFlop.kInput, flipFlop.triggerInput, flipFlop.presetInput, flipFlop.clearInput)) {
            input.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        }
        flipFlop.executionStart(signalHandler)
        flipFlop.jInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        flipFlop.kInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

        // Queue two active edges while Q is still zero, then release both data inputs.
        flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        val firstEdge = flipFlop.createActorData(flipFlop.triggerInput)
        flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        val oppositeEdge = flipFlop.createActorData(flipFlop.triggerInput)
        flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        val secondEdge = flipFlop.createActorData(flipFlop.triggerInput)
        flipFlop.jInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        flipFlop.kInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)

        flipFlop.act(signalHandler, firstEdge)
        assertOutput(flipFlop, true)
        flipFlop.act(signalHandler, oppositeEdge)
        flipFlop.act(signalHandler, secondEdge)
        assertOutput(flipFlop, false)
    }

    private fun assertOutput(flipFlop: JKFlipFlop, state: Boolean) {
        assertEquals(DigitalSignalFactory.of(state), flipFlop.qOutput.getOutgoingSignal(), "Q")
        assertEquals(DigitalSignalFactory.of(!state), flipFlop.qNegOutput.getOutgoingSignal(), "!Q")
    }
}
