package io.antarescircuit.antares.model.flipflop

import io.antarescircuit.antares.AntaresTestRule
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class FlipFlopTestCircuitTest {

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldRejectIncorrectExpectationsAndIdentifyTheOutput() {
        val error = assertFailsWith<AssertionError> {
            FlipFlopTestCircuit(DFlipFlop()).assertMatches("""
                    D C  Q '!Q'
                run {
                    0 0  0 1
                    1 ^1 0 0   // Deliberately wrong: Q should be one
                }
            """)
        }

        assertContains(error.message!!, "output 'Q'")
        assertContains(error.message!!, "expected")
        assertContains(error.message!!, "actual")
    }
}
