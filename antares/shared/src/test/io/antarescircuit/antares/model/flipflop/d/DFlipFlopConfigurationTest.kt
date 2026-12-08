package io.antarescircuit.antares.model.flipflop.d

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DFlipFlopConfigurationTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldKeepDataPortLogicAndNameInSync() {
        val flipFlop = DFlipFlop()
        for (logic in listOf(Logic.NEGATIVE, Logic.POSITIVE)) {
            flipFlop.dataLogic = logic
            assertEquals(logic, flipFlop.dataInput.logic)
            assertEquals(if (logic == Logic.POSITIVE) "D" else "!D", flipFlop.dataInput.name)
        }
    }

    @Test
    fun shouldRequireATriggerWhileAllowingBothTriggerModes() {
        val flipFlop = DFlipFlop()
        assertEquals(Trigger.EDGE, flipFlop.trigger)
        for (trigger in Trigger.entries) {
            flipFlop.trigger = trigger
            assertFailsWith<IllegalArgumentException> { flipFlop.trigger = null }
            assertEquals(trigger, flipFlop.trigger)
        }
    }
}
