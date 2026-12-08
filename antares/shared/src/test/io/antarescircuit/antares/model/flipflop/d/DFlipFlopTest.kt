package io.antarescircuit.antares.model.flipflop.d

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * D-specific state selection: asserted D sets Q, and deasserted D resets Q.
 * The SR suite covers shared clock timing, master/slave operation, asynchronous controls, and lifecycle.
 * These tables exercise both data polarities in edge and level modes, checking Q and !Q on every row.
 */
class DFlipFlopTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldCopyDataOnActiveEdge() {
        val flipFlop = DFlipFlop().apply {
            trigger = Trigger.EDGE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                D C  Q '!Q'
            run {
                0 0  0 1
                1 ^1 1 0   // Asserted D sets Q
                1 ^0 1 0
                0 ^1 0 1   // Deasserted D resets Q
            }
        """)
    }

    @Test
    fun shouldCopyActiveLowDataOnActiveEdge() {
        val flipFlop = DFlipFlop().apply {
            trigger = Trigger.EDGE
            dataLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!D' C  Q '!Q'
            run {
                1    0  0 1
                0    ^1 1 0   // Physical zero asserts !D and sets Q
                0    ^0 1 0
                1    ^1 0 1   // Physical one deasserts !D and resets Q
            }
        """)
    }

    @Test
    fun shouldCopyDataWhileEnabled() {
        val flipFlop = DFlipFlop().apply {
            trigger = Trigger.LEVEL
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                D E Q '!Q'
            run {
                0 1 0 1
                1 1 1 0   // Asserted D sets Q
                0 1 0 1   // Deasserted D resets Q without another enable edge
            }
        """)
    }

    @Test
    fun shouldCopyActiveLowDataWhileEnabled() {
        val flipFlop = DFlipFlop().apply {
            trigger = Trigger.LEVEL
            dataLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!D' E Q '!Q'
            run {
                1    1 0 1
                0    1 1 0   // Physical zero asserts !D and sets Q
                1    1 0 1   // Physical one deasserts !D and resets Q
            }
        """)
    }
}
