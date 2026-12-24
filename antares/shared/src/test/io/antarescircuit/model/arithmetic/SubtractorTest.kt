package io.antarescircuit.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubtractorTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSubtractWithAndWithoutBorrowAtEveryWidth() {
        for (width in BitWidth.PREDEFINED) {
            with(Subtractor(width)) {
                executionInitialize(handler)
                executionStart(handler)
                val max = width.maxValue
                checkDifference(0UL, 0UL, false, 0UL, false)
                checkDifference(0UL, 0UL, true, max, true)
                checkDifference(0UL, 1UL, false, max, true)
                checkDifference(0UL, max, true, 0UL, true)
                checkDifference(max, max, true, max, true)
                checkDifference(max, max, false, 0UL, false)
                checkDifference(max, max - 1UL, true, 0UL, false)
                checkDifference(max, 0UL, false, max, false)
            }
        }
    }

    private fun Subtractor.checkDifference(a: ULong, b: ULong, ci: Boolean, expected: ULong, co: Boolean) {
        inputA.setIncomingSignal(DigitalSignalFactory.of(bitWidth, a), handler)
        inputB.setIncomingSignal(DigitalSignalFactory.of(bitWidth, b), handler)
        carryIn.setIncomingSignal(DigitalSignalFactory.of(ci), handler)
        act(handler, createActorData(carryIn))
        assertEquals(DigitalSignalFactory.of(bitWidth, expected), difference.getOutgoingSignal())
        assertEquals(DigitalSignalFactory.of(co), carryOut.getOutgoingSignal())
    }

    @Test
    fun shouldDisplaySignedDifferencesAndKeepUnsignedBorrow() {
        with(Subtractor()) {
            executionInitialize(handler)
            executionStart(handler)
            assertEquals(DigitalSignalRepresentation.SIGNED, difference.signalRepresentation)

            checkDifference(3UL, 5UL, true, 0xFDUL, true)
            assertEquals("-3", difference.signalRepresentation.represent(difference.getOutgoingSignal()!!))

            // -5 - 2 = -7 without unsigned borrow.
            checkDifference(0xFBUL, 2UL, false, 0xF9UL, false)
            assertEquals("-7", difference.signalRepresentation.represent(difference.getOutgoingSignal()!!))

            // Signed overflow wraps independently of borrow.
            checkDifference(0x80UL, 1UL, false, 127UL, false)
            assertEquals("127", difference.signalRepresentation.represent(difference.getOutgoingSignal()!!))
        }
    }

    @Test
    fun shouldAdjustOnlyDataPinsTogether() {
        with(Subtractor()) {
            assertFalse(adjustBitWidth(carryIn.portId, BitWidth.BW_4))
            assertFalse(adjustBitWidth(carryOut.portId, BitWidth.BW_4))
            assertTrue(adjustBitWidth(inputB.portId, BitWidth.BW_5))
            for (port in listOf(inputA, inputB, difference)) {
                assertEquals(BitWidth.BW_5, port.bitWidth)
            }
            assertEquals(BitWidth.BW_1, carryIn.bitWidth)
            assertEquals(BitWidth.BW_1, carryOut.bitWidth)
        }
    }
}
