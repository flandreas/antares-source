package io.antarescircuit.antares.model.fsm

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.module.AntaresModelModule
import io.antarescircuit.jabbah.base.dsl.SyntaxError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FSMTransitionServiceTest {

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldParseTransitionCondition() {
        val result = AntaresModelModule.fsmTransitionService.parseTransitionCondition("A=0 & B=1")

        assertEquals(2, result.variableNames.size)
        assertTrue(result.variableNames.contains("A"))
        assertTrue(result.variableNames.contains("B"))
    }

    @Test
    fun shouldCollectStandaloneVariables() {
        val result = AntaresModelModule.fsmTransitionService.parseTransitionCondition("E & F=0")

        assertEquals(setOf("E", "F"), result.variableNames)
    }

    @Test
    fun shouldRejectTrailingText() {
        assertFailsWith<SyntaxError> { AntaresModelModule.fsmTransitionService.parseTransitionCondition("E & foo((") }
        assertFailsWith<SyntaxError> { AntaresModelModule.fsmTransitionService.parseTransitionCondition("not E") }
    }
}
