package io.antarescircuit.antares.model.flipflop.sr

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test

/** Unclocked SR latch: set, reset, and hold, with physical input levels shown explicitly. */
class SRFlipFlopNoTriggerTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSetResetAndHoldWithoutATrigger() {
        val flipFlop = SRFlipFlop().apply {
            trigger = null
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  Q  '!Q'
            run {
                0  0  0  1      // Initial state
                1  0  1  0      // Set immediately
                0  0  1  0      // Hold after set is released
                0  1  0  1      // Reset immediately
                0  0  0  1      // Hold after reset is released
            }
        """)
    }

    @Test
    fun shouldSetAndHoldWithActiveLowSet() {
        val flipFlop = SRFlipFlop().apply {
            trigger = null
            setLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' R  Q  '!Q'
            run {
                1    0  0  1      // Initial state
                0    0  1  0      // Set immediately
                1    0  1  0      // Hold after set is released
                1    1  0  1      // Reset immediately
                1    0  0  1      // Hold after reset is released
            }
        """)
    }

    @Test
    fun shouldResetAndHoldWithActiveLowReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = null
            resetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  '!R' Q  '!Q'
            run {
                0  1    0  1      // Initial state
                1  1    1  0      // Set immediately
                0  1    1  0      // Hold after set is released
                0  0    0  1      // Reset immediately
                0  1    0  1      // Hold after reset is released
            }
        """)
    }
}
