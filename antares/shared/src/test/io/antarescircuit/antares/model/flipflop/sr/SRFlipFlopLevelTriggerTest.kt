package io.antarescircuit.antares.model.flipflop.sr

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.FlipFlopTestCircuit
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test

/** Enabled SR latch: inputs act while enabled and asynchronous controls always take priority. */
class SRFlipFlopLevelTriggerTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSetOnlyWhileEnabled() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  E  Q  '!Q'
            run {
                0  0  0  0  1      // Initial state
                1  0  0  0  1      // Disabled: set cannot change Q
                0  0  0  0  1
                0  0  ^1 0  1
                1  0  1  1  0      // Enabled: consume set without another enable edge
                0  0  1  1  0      // Neither input asserted: hold
                0  1  1  0  1      // Enabled: consume reset immediately
            }
        """)
    }

    @Test
    fun shouldSetOnlyWhileEnabledWithActiveLowSet() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
            setLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                '!S' R  E  Q  '!Q'
            run {
                1    0  0  0  1      // Initial state
                0    0  0  0  1      // Disabled: set cannot change Q
                1    0  0  0  1
                1    0  ^1 0  1
                0    0  1  1  0      // Enabled: consume set without another enable edge
                1    0  1  1  0      // Neither input asserted: hold
                1    1  1  0  1      // Enabled: consume reset immediately
            }
        """)
    }

    @Test
    fun shouldResetOnlyWhileEnabled() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  E  Q  '!Q'
            run {
                0  0  0  0  1      // Initial state
                0  0  ^1 0  1
                1  0  1  1  0
                0  0  1  1  0
                0  1  1  0  1      // Enabled: consume reset
                0  0  1  0  1      // Neither input asserted: hold zero
                1  0  1  1  0
                0  0  1  1  0
                0  0  ^0 1  0      // Disable with Q set
                0  1  0  1  0      // Disabled: reset cannot change Q
                0  1  ^1 0  1      // Enabling consumes the asserted reset
            }
        """)
    }

    @Test
    fun shouldResetOnlyWhileEnabledWithActiveLowReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
            resetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  '!R' E  Q  '!Q'
            run {
                0  1    0  0  1      // Initial state
                0  1    ^1 0  1
                1  1    1  1  0
                0  1    1  1  0
                0  0    1  0  1      // Enabled: consume reset
                0  1    1  0  1      // Neither input asserted: hold zero
                1  1    1  1  0
                0  1    1  1  0
                0  1    ^0 1  0      // Disable with Q set
                0  0    0  1  0      // Disabled: reset cannot change Q
                0  0    ^1 0  1      // Enabling consumes the asserted reset
            }
        """)
    }

    @Test
    fun shouldPresetAsynchronouslyAndOverrideReset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
            usePresetClear = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  E  PRE Q  '!Q'
            run {
                0  0  0  0   0  1      // Initial state
                0  0  0  1   1  0      // Preset acts even while disabled
                0  0  0  0   1  0      // Releasing preset while disabled holds
                0  1  0  0   1  0      // Disabled: reset waits
                0  1  0  1   1  0
                0  1  ^1 1   1  0      // Preset overrides enabled reset
                0  1  1  0   0  1      // Enabled reset acts immediately when preset is released
            }
        """)
    }

    @Test
    fun shouldPresetAsynchronouslyAndOverrideResetWithActiveLowPreset() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
            usePresetClear = true
            presetLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  E  '!(PRE)' Q  '!Q'
            run {
                0  0  0  1        0  1      // Initial state
                0  0  0  0        1  0      // Preset acts even while disabled
                0  0  0  1        1  0      // Releasing preset while disabled holds
                0  1  0  1        1  0      // Disabled: reset waits
                0  1  0  0        1  0
                0  1  ^1 0        1  0      // Preset overrides enabled reset
                0  1  1  1        0  1      // Enabled reset acts immediately when preset is released
            }
        """)
    }

    @Test
    fun shouldClearAsynchronouslyAndOverrideSet() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
            usePresetClear = true
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  E  CLR Q  '!Q'
            run {
                0  0  0  0   0  1      // Initial state
                0  0  ^1 0   0  1
                1  0  1  0   1  0
                1  0  ^0 0   1  0
                1  0  0  1   0  1      // Clear acts even while disabled
                1  0  0  0   0  1      // Releasing clear while disabled holds
                1  0  0  1   0  1
                1  0  ^1 1   0  1      // Clear overrides enabled set
                1  0  1  0   1  0      // Enabled set acts immediately when clear is released
            }
        """)
    }

    @Test
    fun shouldClearAsynchronouslyAndOverrideSetWithActiveLowClear() {
        val flipFlop = SRFlipFlop().apply {
            trigger = Trigger.LEVEL
            usePresetClear = true
            clearLogic = Logic.NEGATIVE
        }

        FlipFlopTestCircuit(flipFlop).assertMatches("""
                S  R  E  '!(CLR)' Q  '!Q'
            run {
                0  0  0  1        0  1      // Initial state
                0  0  ^1 1        0  1
                1  0  1  1        1  0
                1  0  ^0 1        1  0
                1  0  0  0        0  1      // Clear acts even while disabled
                1  0  0  1        0  1      // Releasing clear while disabled holds
                1  0  0  0        0  1
                1  0  ^1 0        0  1      // Clear overrides enabled set
                1  0  1  1        1  0      // Enabled set acts immediately when clear is released
            }
        """)
    }
}
