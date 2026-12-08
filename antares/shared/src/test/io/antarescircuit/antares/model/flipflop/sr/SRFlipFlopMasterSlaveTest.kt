package io.antarescircuit.antares.model.flipflop.sr

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test

/** Master/slave SR flip-flop: sample on the active edge and publish on the opposite edge. */
class SRFlipFlopMasterSlaveTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdge() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  Q  '!Q'
            run {
                0  0  0  0  1      // Initial state
                0  0  ^1 0  1
                0  0  ^0 0  1      // Neither input asserted: keep zero
                1  0  0  0  1
                1  0  ^1 0  1      // Sample set; Q still holds
                0  0  1  0  1      // Changing set cannot alter the sample
                0  0  ^0 1  0      // Publish the sampled set
                0  0  ^1 1  0      // Sample hold with neither input asserted
                0  1  1  1  0      // A reset arriving after sampling must wait
                0  1  ^0 1  0      // Publish hold, not the late reset
                0  0  0  1  0
                0  0  ^1 1  0
                0  0  ^0 1  0      // Neither input asserted: keep one
                0  1  0  1  0
                0  1  ^1 1  0      // Sample reset; Q still holds
                0  0  1  1  0      // Changing reset cannot alter the sample
                0  0  ^0 0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithActiveLowSet() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            setLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' R  C  Q  '!Q'
            run {
                1    0  0  0  1      // Initial state
                1    0  ^1 0  1
                1    0  ^0 0  1      // Neither input asserted: keep zero
                0    0  0  0  1
                0    0  ^1 0  1      // Sample set; Q still holds
                1    0  1  0  1      // Changing set cannot alter the sample
                1    0  ^0 1  0      // Publish the sampled set
                1    0  ^1 1  0      // Sample hold with neither input asserted
                1    1  1  1  0      // A reset arriving after sampling must wait
                1    1  ^0 1  0      // Publish hold, not the late reset
                1    0  0  1  0
                1    0  ^1 1  0
                1    0  ^0 1  0      // Neither input asserted: keep one
                1    1  0  1  0
                1    1  ^1 1  0      // Sample reset; Q still holds
                1    0  1  1  0      // Changing reset cannot alter the sample
                1    0  ^0 0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithActiveLowReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            resetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  '!R' C  Q  '!Q'
            run {
                0  1    0  0  1      // Initial state
                0  1    ^1 0  1
                0  1    ^0 0  1      // Neither input asserted: keep zero
                1  1    0  0  1
                1  1    ^1 0  1      // Sample set; Q still holds
                0  1    1  0  1      // Changing set cannot alter the sample
                0  1    ^0 1  0      // Publish the sampled set
                0  1    ^1 1  0      // Sample hold with neither input asserted
                0  0    1  1  0      // A reset arriving after sampling must wait
                0  0    ^0 1  0      // Publish hold, not the late reset
                0  1    0  1  0
                0  1    ^1 1  0
                0  1    ^0 1  0      // Neither input asserted: keep one
                0  0    0  1  0
                0  0    ^1 1  0      // Sample reset; Q still holds
                0  1    1  1  0      // Changing reset cannot alter the sample
                0  1    ^0 0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithActiveLowSetAndReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            setLogic = Logic.NEGATIVE
            resetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' '!R' C  Q  '!Q'
            run {
                1    1    0  0  1      // Initial state
                1    1    ^1 0  1
                1    1    ^0 0  1      // Neither input asserted: keep zero
                0    1    0  0  1
                0    1    ^1 0  1      // Sample set; Q still holds
                1    1    1  0  1      // Changing set cannot alter the sample
                1    1    ^0 1  0      // Publish the sampled set
                1    1    ^1 1  0      // Sample hold with neither input asserted
                1    0    1  1  0      // A reset arriving after sampling must wait
                1    0    ^0 1  0      // Publish hold, not the late reset
                1    1    0  1  0
                1    1    ^1 1  0
                1    1    ^0 1  0      // Neither input asserted: keep one
                1    0    0  1  0
                1    0    ^1 1  0      // Sample reset; Q still holds
                1    1    1  1  0      // Changing reset cannot alter the sample
                1    1    ^0 0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithFallingClock() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            triggerLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  '!C' Q  '!Q'
            run {
                0  0  1    0  1      // Initial state
                0  0  ^0   0  1
                0  0  ^1   0  1      // Neither input asserted: keep zero
                1  0  1    0  1
                1  0  ^0   0  1      // Sample set; Q still holds
                0  0  0    0  1      // Changing set cannot alter the sample
                0  0  ^1   1  0      // Publish the sampled set
                0  0  ^0   1  0      // Sample hold with neither input asserted
                0  1  0    1  0      // A reset arriving after sampling must wait
                0  1  ^1   1  0      // Publish hold, not the late reset
                0  0  1    1  0
                0  0  ^0   1  0
                0  0  ^1   1  0      // Neither input asserted: keep one
                0  1  1    1  0
                0  1  ^0   1  0      // Sample reset; Q still holds
                0  0  0    1  0      // Changing reset cannot alter the sample
                0  0  ^1   0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithActiveLowSetAndFallingClock() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            setLogic = Logic.NEGATIVE
            triggerLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' R  '!C' Q  '!Q'
            run {
                1    0  1    0  1      // Initial state
                1    0  ^0   0  1
                1    0  ^1   0  1      // Neither input asserted: keep zero
                0    0  1    0  1
                0    0  ^0   0  1      // Sample set; Q still holds
                1    0  0    0  1      // Changing set cannot alter the sample
                1    0  ^1   1  0      // Publish the sampled set
                1    0  ^0   1  0      // Sample hold with neither input asserted
                1    1  0    1  0      // A reset arriving after sampling must wait
                1    1  ^1   1  0      // Publish hold, not the late reset
                1    0  1    1  0
                1    0  ^0   1  0
                1    0  ^1   1  0      // Neither input asserted: keep one
                1    1  1    1  0
                1    1  ^0   1  0      // Sample reset; Q still holds
                1    0  0    1  0      // Changing reset cannot alter the sample
                1    0  ^1   0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithActiveLowResetAndFallingClock() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            resetLogic = Logic.NEGATIVE
            triggerLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  '!R' '!C' Q  '!Q'
            run {
                0  1    1    0  1      // Initial state
                0  1    ^0   0  1
                0  1    ^1   0  1      // Neither input asserted: keep zero
                1  1    1    0  1
                1  1    ^0   0  1      // Sample set; Q still holds
                0  1    0    0  1      // Changing set cannot alter the sample
                0  1    ^1   1  0      // Publish the sampled set
                0  1    ^0   1  0      // Sample hold with neither input asserted
                0  0    0    1  0      // A reset arriving after sampling must wait
                0  0    ^1   1  0      // Publish hold, not the late reset
                0  1    1    1  0
                0  1    ^0   1  0
                0  1    ^1   1  0      // Neither input asserted: keep one
                0  0    1    1  0
                0  0    ^0   1  0      // Sample reset; Q still holds
                0  1    0    1  0      // Changing reset cannot alter the sample
                0  1    ^1   0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldSampleOnActiveEdgeAndPublishOnOppositeEdgeWithActiveLowSetResetAndFallingClock() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            setLogic = Logic.NEGATIVE
            resetLogic = Logic.NEGATIVE
            triggerLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' '!R' '!C' Q  '!Q'
            run {
                1    1    1    0  1      // Initial state
                1    1    ^0   0  1
                1    1    ^1   0  1      // Neither input asserted: keep zero
                0    1    1    0  1
                0    1    ^0   0  1      // Sample set; Q still holds
                1    1    0    0  1      // Changing set cannot alter the sample
                1    1    ^1   1  0      // Publish the sampled set
                1    1    ^0   1  0      // Sample hold with neither input asserted
                1    0    0    1  0      // A reset arriving after sampling must wait
                1    0    ^1   1  0      // Publish hold, not the late reset
                1    1    1    1  0
                1    1    ^0   1  0
                1    1    ^1   1  0      // Neither input asserted: keep one
                1    0    1    1  0
                1    0    ^0   1  0      // Sample reset; Q still holds
                1    1    0    1  0      // Changing reset cannot alter the sample
                1    1    ^1   0  1      // Publish the sampled reset
            }
        """)
    }

    @Test
    fun shouldKeepSetPriorityWhenBothInputsAreAsserted() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  Q  '!Q'
            run {
                0  0  0  0  1      // Initial state
                1  0  0  0  1
                1  1  0  0  1      // Assert both data inputs
                1  1  ^1 0  1      // Sample set priority; Q still holds
                1  1  ^0 1  0      // Set wins over reset
            }
        """)
    }

    @Test
    fun shouldKeepSetPriorityWhenBothInputsAreAssertedWithActiveLowInputs() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            setLogic = Logic.NEGATIVE
            resetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' '!R' C  Q  '!Q'
            run {
                1    1    0  0  1      // Initial state
                0    1    0  0  1
                0    0    0  0  1      // Assert both data inputs
                0    0    ^1 0  1      // Sample set priority; Q still holds
                0    0    ^0 1  0      // Set wins over reset
            }
        """)
    }

    @Test
    fun shouldDiscardPendingResetWhenPreset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            usePresetClear = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  PRE Q  '!Q'
            run {
                0  0  0  0   0  1      // Initial state
                0  0  0  1   1  0
                0  0  0  0   1  0
                0  1  0  0   1  0
                0  1  ^1 0   1  0      // Sample reset without publishing it
                0  1  1  1   1  0      // Preset cancels the pending reset
                0  1  1  0   1  0
                0  1  ^0 0   1  0      // The canceled reset must not be published
                0  1  ^1 0   1  0      // Sample a fresh reset
                0  1  ^0 0   0  1      // Publish the fresh reset
            }
        """)
    }

    @Test
    fun shouldDiscardPendingResetWhenPresetWithActiveLowPreset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            usePresetClear = true
            presetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  '!(PRE)' Q  '!Q'
            run {
                0  0  0  1        0  1      // Initial state
                0  0  0  0        1  0
                0  0  0  1        1  0
                0  1  0  1        1  0
                0  1  ^1 1        1  0      // Sample reset without publishing it
                0  1  1  0        1  0      // Preset cancels the pending reset
                0  1  1  1        1  0
                0  1  ^0 1        1  0      // The canceled reset must not be published
                0  1  ^1 1        1  0      // Sample a fresh reset
                0  1  ^0 1        0  1      // Publish the fresh reset
            }
        """)
    }

    @Test
    fun shouldDiscardPendingSetWhenCleared() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            usePresetClear = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  CLR Q  '!Q'
            run {
                0  0  0  0   0  1      // Initial state
                1  0  0  0   0  1
                1  0  ^1 0   0  1
                1  0  ^0 0   1  0
                1  0  ^1 0   1  0      // Sample set again
                1  0  1  1   0  1      // Clear cancels the pending set
                1  0  1  0   0  1
                1  0  ^0 0   0  1      // The canceled set must not be published
                1  0  ^1 0   0  1      // Sample a fresh set
                1  0  ^0 0   1  0      // Publish the fresh set
            }
        """)
    }

    @Test
    fun shouldDiscardPendingSetWhenClearedWithActiveLowClear() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
            usePresetClear = true
            clearLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  '!(CLR)' Q  '!Q'
            run {
                0  0  0  1        0  1      // Initial state
                1  0  0  1        0  1
                1  0  ^1 1        0  1
                1  0  ^0 1        1  0
                1  0  ^1 1        1  0      // Sample set again
                1  0  1  0        0  1      // Clear cancels the pending set
                1  0  1  1        0  1
                1  0  ^0 1        0  1      // The canceled set must not be published
                1  0  ^1 1        0  1      // Sample a fresh set
                1  0  ^0 1        1  0      // Publish the fresh set
            }
        """)
    }

    @Test
    fun shouldDiscardPendingStateWhenSimulationRestarts() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
        }

        FlipFlopTestCircuit(flipFlop, inputStartValues = mapOf("C" to true)).assertMatches("""
                S  R  C  Q  '!Q'
            run {
                0  0  1  0  1      // Start with the clock already high
                0  0  ^0 0  1
                1  0  0  0  1
                1  0  ^1 0  1      // Leave a sampled set pending when stopping
            }
            run {
                0  0  1  0  1      // Restart initializes Q and discards the pending set
                0  0  ^0 0  1      // The first falling edge must not publish the old set
            }
        """)
    }

    @Test
    fun shouldNotSampleClockDuringInitialization() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            masterSlave = true
        }

        FlipFlopTestCircuit(flipFlop, inputStartValues = mapOf("S" to true, "C" to true)).assertMatches("""
                S  R  C  Q  '!Q'
            run {
                1  0  1  0  1      // Set and clock are already asserted during initialization
                1  0  ^0 0  1      // Initialization must not have sampled set
                0  0  0  0  1
                1  0  0  0  1
                1  0  ^1 0  1      // An ordinary active edge now samples set
                1  0  ^0 1  0      // The ordinary opposite edge publishes set
            }
        """)
    }
}
