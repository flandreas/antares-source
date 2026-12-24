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

class AdderTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldAddWithAndWithoutCarryAtEveryWidth() {
        for (width in BitWidth.PREDEFINED) {
            with(Adder(width)) {
                executionInitialize(handler)
                executionStart(handler)
                val max = width.maxValue
                checkSum(0UL, 0UL, false, 0UL, false)
                checkSum(0UL, 0UL, true, 1UL, false)
                checkSum(max - 1UL, 1UL, false, max, false)
                checkSum(max - 1UL, 1UL, true, 0UL, true)
                checkSum(max, 1UL, false, 0UL, true)
                checkSum(max, max, true, max, true)
                checkSum(0UL, max, false, max, false)
            }
        }
    }

    private fun Adder.checkSum(a: ULong, b: ULong, ci: Boolean, expected: ULong, co: Boolean) {
        inputA.setIncomingSignal(DigitalSignalFactory.of(bitWidth, a), handler)
        inputB.setIncomingSignal(DigitalSignalFactory.of(bitWidth, b), handler)
        carryIn.setIncomingSignal(DigitalSignalFactory.of(ci), handler)
        act(handler, createActorData(carryIn))
        assertEquals(DigitalSignalFactory.of(bitWidth, expected), sum.getOutgoingSignal())
        assertEquals(DigitalSignalFactory.of(co), carryOut.getOutgoingSignal())
    }

    @Test
    fun shouldDisplayTwosComplementSumsAndKeepUnsignedCarry() {
        with(Adder(BitWidth.BW_8)) {
            executionInitialize(handler)
            executionStart(handler)
            assertEquals(DigitalSignalRepresentation.SIGNED, sum.signalRepresentation)

            // -5 + 2 + 1 = -2
            checkSum(0xFBUL, 2UL, true, 0xFEUL, false)
            assertEquals("-2", sum.signalRepresentation.represent(sum.getOutgoingSignal()!!))

            // -5 + -2 = -7 with carry-out
            checkSum(0xFBUL, 0xFEUL, false, 0xF9UL, true)
            assertEquals("-7", sum.signalRepresentation.represent(sum.getOutgoingSignal()!!))

            // Signed overflow wraps without carry-out.
            checkSum(127UL, 1UL, false, 128UL, false)
            assertEquals("-128", sum.signalRepresentation.represent(sum.getOutgoingSignal()!!))
        }
    }

    @Test
    fun shouldAdjustOnlyDataPinsTogether() {
        with(Adder()) {
            assertFalse(adjustBitWidth(carryIn.portId, BitWidth.BW_4))
            assertFalse(adjustBitWidth(carryOut.portId, BitWidth.BW_4))
            assertTrue(adjustBitWidth(inputB.portId, BitWidth.BW_5))
            for (port in listOf(inputA, inputB, sum)) {
                assertEquals(BitWidth.BW_5, port.bitWidth)
            }
            assertEquals(BitWidth.BW_1, carryIn.bitWidth)
            assertEquals(BitWidth.BW_1, carryOut.bitWidth)
        }
    }
}
