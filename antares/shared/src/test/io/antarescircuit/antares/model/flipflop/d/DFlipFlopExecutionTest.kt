package io.antarescircuit.antares.model.flipflop.d

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Checks that DFlipFlop's state selection reads sampled D rather than the live input. */
class DFlipFlopExecutionTest {

    private val signalHandler = mock<SignalHandler>(MockMode.autofill)

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldUseDataSampledAtClockArrival() {
        val flipFlop = DFlipFlop()
        flipFlop.executionInitialize(signalHandler)
        with(flipFlop) {
            for (input in listOf(dataInput, triggerInput, presetInput, clearInput)) {
                input.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
            }
        }
        flipFlop.executionStart(signalHandler)

        flipFlop.dataInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        flipFlop.triggerInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        val edge = flipFlop.createActorData(flipFlop.triggerInput)

        // Settled TestCase rows cannot change D between clock arrival and calculation.
        flipFlop.dataInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        flipFlop.act(signalHandler, edge)

        assertEquals(DigitalSignalFactory.of(true), flipFlop.qOutput.getOutgoingSignal(), "Sampled D sets Q")
        assertEquals(DigitalSignalFactory.of(false), flipFlop.qNegOutput.getOutgoingSignal(), "!Q complements Q")
    }
}
