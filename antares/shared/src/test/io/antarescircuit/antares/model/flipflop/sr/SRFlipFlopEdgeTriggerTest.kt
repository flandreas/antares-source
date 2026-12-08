package io.antarescircuit.antares.model.flipflop.sr

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test

/** Edge-triggered SR flip-flop: only active clock edges consume set and reset. */
class SRFlipFlopEdgeTriggerTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSetOnlyOnActiveEdge() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  Q  '!Q'
            run {
                0  0  0  0  1      // Initial state
                0  0  ^1 0  1      // An edge with neither input asserted holds
                0  0  ^0 0  1
                1  0  0  0  1      // Set alone cannot change Q
                1  0  ^1 1  0      // Active edge consumes set
                0  0  1  1  0      // Release set while the clock stays high
                0  0  ^0 1  0      // Opposite edge holds
                0  1  0  1  0      // Reset also waits for an active edge
                0  1  ^1 0  1
            }
        """)
    }

    @Test
    fun shouldSetOnlyOnActiveEdgeWithActiveLowSet() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            setLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' R  C  Q  '!Q'
            run {
                1    0  0  0  1      // Initial state
                1    0  ^1 0  1      // An edge with neither input asserted holds
                1    0  ^0 0  1
                0    0  0  0  1      // Set alone cannot change Q
                0    0  ^1 1  0      // Active edge consumes set
                1    0  1  1  0      // Release set while the clock stays high
                1    0  ^0 1  0      // Opposite edge holds
                1    1  0  1  0      // Reset also waits for an active edge
                1    1  ^1 0  1
            }
        """)
    }

    @Test
    fun shouldResetOnlyOnActiveEdge() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  Q  '!Q'
            run {
                0  0  0  0  1      // Initial state
                1  0  0  0  1
                1  0  ^1 1  0      // Set on the active edge
                0  0  1  1  0
                0  0  ^0 1  0
                0  0  ^1 1  0      // Neither input asserted: hold
                0  0  ^0 1  0
                0  1  0  1  0      // Reset alone cannot change Q
                0  1  ^1 0  1      // Active edge consumes reset
                0  0  1  0  1
                0  0  ^0 0  1
                0  0  ^1 0  1      // Neither input asserted: keep zero
                0  0  ^0 0  1
            }
        """)
    }

    @Test
    fun shouldResetOnlyOnActiveEdgeWithActiveLowReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            resetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  '!R' C  Q  '!Q'
            run {
                0  1    0  0  1      // Initial state
                1  1    0  0  1
                1  1    ^1 1  0      // Set on the active edge
                0  1    1  1  0
                0  1    ^0 1  0
                0  1    ^1 1  0      // Neither input asserted: hold
                0  1    ^0 1  0
                0  0    0  1  0      // Reset alone cannot change Q
                0  0    ^1 0  1      // Active edge consumes reset
                0  1    1  0  1
                0  1    ^0 0  1
                0  1    ^1 0  1      // Neither input asserted: keep zero
                0  1    ^0 0  1
            }
        """)
    }

    @Test
    fun shouldPresetAsynchronouslyAndOverrideReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            usePresetClear = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  PRE Q  '!Q'
            run {
                0  0  0  0   0  1      // Initial state
                0  1  0  0   0  1
                0  1  0  1   1  0      // Preset overrides reset without a clock edge
                0  1  0  0   1  0      // Releasing preset holds until the next active edge
                0  1  0  1   1  0
                0  1  ^1 1   1  0      // Preset overrides clocked reset
                0  1  1  0   1  0      // Releasing preset while C stays high creates no edge
                0  1  ^0 0   1  0
                0  1  ^1 0   0  1      // Clocked reset resumes
            }
        """)
    }

    @Test
    fun shouldPresetAsynchronouslyAndOverrideResetWithActiveLowPreset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            usePresetClear = true
            presetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  '!(PRE)' Q  '!Q'
            run {
                0  0  0  1        0  1      // Initial state
                0  1  0  1        0  1
                0  1  0  0        1  0      // Preset overrides reset without a clock edge
                0  1  0  1        1  0      // Releasing preset holds until the next active edge
                0  1  0  0        1  0
                0  1  ^1 0        1  0      // Preset overrides clocked reset
                0  1  1  1        1  0      // Releasing preset while C stays high creates no edge
                0  1  ^0 1        1  0
                0  1  ^1 1        0  1      // Clocked reset resumes
            }
        """)
    }

    @Test
    fun shouldClearAsynchronouslyAndOverrideSet() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            usePresetClear = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  CLR Q  '!Q'
            run {
                0  0  0  0   0  1      // Initial state
                1  0  0  0   0  1
                1  0  ^1 0   1  0
                1  0  ^0 0   1  0
                1  0  0  1   0  1      // Clear overrides set without a clock edge
                1  0  0  0   0  1      // Releasing clear retains zero
                1  0  0  1   0  1
                1  0  ^1 1   0  1      // Clear overrides clocked set
                1  0  1  0   0  1      // Releasing clear while C stays high creates no edge
                1  0  ^0 0   0  1
                1  0  ^1 0   1  0      // Clocked set resumes
                1  0  ^0 0   1  0
            }
        """)
    }

    @Test
    fun shouldClearAsynchronouslyAndOverrideSetWithActiveLowClear() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.EDGE
            usePresetClear = true
            clearLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  C  '!(CLR)' Q  '!Q'
            run {
                0  0  0  1        0  1      // Initial state
                1  0  0  1        0  1
                1  0  ^1 1        1  0
                1  0  ^0 1        1  0
                1  0  0  0        0  1      // Clear overrides set without a clock edge
                1  0  0  1        0  1      // Releasing clear retains zero
                1  0  0  0        0  1
                1  0  ^1 0        0  1      // Clear overrides clocked set
                1  0  1  1        0  1      // Releasing clear while C stays high creates no edge
                1  0  ^0 1        0  1
                1  0  ^1 1        1  0      // Clocked set resumes
                1  0  ^0 1        1  0
            }
        """)
    }
}
