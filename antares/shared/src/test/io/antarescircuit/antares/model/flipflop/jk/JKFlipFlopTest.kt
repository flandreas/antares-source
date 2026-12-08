package io.antarescircuit.antares.model.flipflop.jk

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import io.antarescircuit.antares.model.flipflop.JKFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test

/** JK state selection; the SR suite covers the shared AbstractFlipFlop execution behavior. */
class JKFlipFlopTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldApplyTruthTableWithEachInputPolarity() {
        for (jLogic in Logic.entries) {
            for (kLogic in Logic.entries) {
                val flipFlop = JKFlipFlop().apply {
                    this.jLogic = jLogic
                    this.kLogic = kLogic
                }
                val j = if (jLogic == Logic.POSITIVE) 1 else 0
                val k = if (kLogic == Logic.POSITIVE) 1 else 0

                FlipFlopTestCircuit(flipFlop).assertMatches("""
                        '${flipFlop.jInput.name}' '${flipFlop.kInput.name}' C Q '!Q'
                    run {
                        ${1 - j} ${1 - k} 0  0 1
                        $j       ${1 - k} ^1 1 0   // J alone sets Q
                        $j       ${1 - k} ^0 1 0
                        ${1 - j} ${1 - k} ^1 1 0   // Neither input holds one
                        ${1 - j} ${1 - k} ^0 1 0
                        ${1 - j} $k       ^1 0 1   // K alone resets Q
                        ${1 - j} $k       ^0 0 1
                        ${1 - j} ${1 - k} ^1 0 1   // Neither input holds zero
                        ${1 - j} ${1 - k} ^0 0 1
                        $j       $k       ^1 1 0   // Both inputs toggle zero to one
                        $j       $k       ^0 1 0
                        $j       $k       ^1 0 1   // Both inputs toggle one to zero
                        $j       $k       ^0 0 1
                        $j       $k       ^1 1 0   // Repeated toggles use the current state
                    }
                """)
            }
        }
    }

    @Test
    fun shouldToggleFromCurrentStateInMasterSlaveMode() {
        val flipFlop = JKFlipFlop().apply {
            masterSlave = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                J K C  Q '!Q'
            run {
                0 0 0  0 1
                1 1 ^1 0 1   // Sample toggle from zero
                0 0 1  0 1   // Releasing J/K does not change the sampled toggle
                0 0 ^0 1 0
                1 1 ^1 1 0   // Sample toggle from one
                1 1 ^0 0 1
                1 1 ^1 0 1   // Sustained J/K toggle on every clock cycle
                1 1 ^0 1 0
            }
        """)
    }
}
