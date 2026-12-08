package io.antarescircuit.antares.model.flipflop.sr

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Execution details that settled TestCase rows cannot express: queued actor data and mid-run configuration changes.
 * The SR truth tables, including initialization and restart, live in this package.
 */
class SRFlipFlopExecutionTest {

    private val signalHandler = mock<SignalHandler>(MockMode.autofill)

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSampleDataAndClockWhenEdgeArrivesBeforeCalculation() {
        val flipFlop = createMasterSlaveFlipFlop()
        drive(flipFlop, flipFlop.setInput, true)

        // Queue both clock edges and change S before calculating either event.
        flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        val activeEdge = flipFlop.createActorData(flipFlop.triggerInput)
        flipFlop.setInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        val oppositeEdge = flipFlop.createActorData(flipFlop.triggerInput)

        flipFlop.act(signalHandler, activeEdge)
        assertOutput(flipFlop, false)
        flipFlop.act(signalHandler, oppositeEdge)
        assertOutput(flipFlop, true)
    }

    @Test
    fun shouldDiscardPendingStateWhenMasterSlaveModeChanges() {
        val flipFlop = createMasterSlaveFlipFlop()
        drive(flipFlop, flipFlop.setInput, true)
        drive(flipFlop, flipFlop.triggerInput, true)
        assertOutput(flipFlop, false)

        flipFlop.masterSlave = false
        flipFlop.masterSlave = true

        drive(flipFlop, flipFlop.triggerInput, false)
        assertOutput(flipFlop, false)
    }

    private fun createMasterSlaveFlipFlop() = SRFlipFlop().apply {
        masterSlave = true
        executionInitialize(signalHandler)
        for (input in listOf(setInput, resetInput, triggerInput, presetInput, clearInput)) {
            input.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        }
        executionStart(signalHandler)
    }

    private fun drive(flipFlop: SRFlipFlop, input: DigitalPort, value: Boolean) {
        input.setIncomingSignal(DigitalSignalFactory.of(value), signalHandler)
        flipFlop.act(signalHandler, flipFlop.createActorData(input))
    }

    private fun assertOutput(flipFlop: SRFlipFlop, state: Boolean) {
        assertEquals(DigitalSignalFactory.of(state), flipFlop.qOutput.getOutgoingSignal(), "Q")
        assertEquals(DigitalSignalFactory.of(!state), flipFlop.qNegOutput.getOutgoingSignal(), "!Q")
    }
}
