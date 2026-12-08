package io.antarescircuit.antares.model.flipflop.t

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import io.antarescircuit.antares.model.flipflop.TFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test

/** T state selection; the SR suite covers the shared AbstractFlipFlop execution behavior. */
class TFlipFlopTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldToggleWhenAssertedAndHoldOtherwiseWithEachInputPolarity() {
        for (logic in Logic.entries) {
            val flipFlop = TFlipFlop().apply {
                tLogic = logic
            }
            val asserted = if (logic == Logic.POSITIVE) 1 else 0
            val deasserted = 1 - asserted

            FlipFlopTestCircuit(flipFlop).assertMatches("""
                    '${flipFlop.tInput.name}' C  Q '!Q'
                run {
                    $deasserted 0  0 1
                    $deasserted ^1 0 1   // Deasserted T holds zero
                    $deasserted ^0 0 1
                    $asserted   ^1 1 0   // Asserted T toggles zero to one
                    $asserted   ^0 1 0
                    $deasserted ^1 1 0   // Deasserted T holds one
                    $deasserted ^0 1 0
                    $asserted   ^1 0 1   // Asserted T toggles one to zero
                    $asserted   ^0 0 1
                    $asserted   ^1 1 0   // Sustained T keeps toggling
                    $asserted   ^0 1 0
                    $asserted   ^1 0 1
                }
            """)
        }
    }

    @Test
    fun shouldToggleFromCurrentStateInMasterSlaveMode() {
        val flipFlop = TFlipFlop().apply {
            masterSlave = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                T C  Q '!Q'
            run {
                0 0  0 1
                1 ^1 0 1   // Sample toggle from zero
                0 1  0 1   // Releasing T does not change the sampled toggle
                0 ^0 1 0
                0 ^1 1 0   // Deasserted T samples hold
                1 1  1 0   // Late T assertion must wait for the next sample
                1 ^0 1 0
                1 ^1 1 0   // Sample toggle from one
                1 ^0 0 1
                1 ^1 0 1   // Sustained T toggles on every clock cycle
                1 ^0 1 0
            }
        """)
    }
}
