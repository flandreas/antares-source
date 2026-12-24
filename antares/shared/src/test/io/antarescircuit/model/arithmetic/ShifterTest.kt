package io.antarescircuit.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShifterTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    private fun shifter(width: Int = 8) = Shifter(BitWidth.of(width)).apply {
        executionInitialize(handler)
        executionStart(handler)
    }

    private fun Shifter.checkShift(bits: ULong, distance: Int, expected: ULong) {
        inputA.setIncomingSignal(DigitalSignalFactory.of(bitWidth, bits), handler)
        inputB.setIncomingSignal(DigitalSignalFactory.of(inputB.bitWidth, distance.toLong()), handler)
        act(handler, createActorData(inputB))
        assertEquals(DigitalSignalFactory.of(bitWidth, expected), resultPort.getOutgoingSignal())
    }

    @Test
    fun shouldSizeDistanceForEveryWordWidth() {
        with(Shifter()) {
            assertFalse(adjustBitWidth(inputB.portId, BitWidth.BW_4))
            assertFalse(adjustBitWidth(directionInput.portId, BitWidth.BW_4))
            for (n in 1..64) {
                val width = BitWidth.of(n)
                assertTrue(adjustBitWidth(resultPort.portId, width))
                assertEquals(width, inputA.bitWidth)
                assertEquals(width, resultPort.bitWidth)
                assertEquals(BitWidth.BW_1, directionInput.bitWidth)
                val w = inputB.bitWidth.width
                assertTrue(1 shl w >= n)
                assertTrue(w == 1 || 1 shl (w - 1) < n)
            }
        }
    }

    @Test
    fun shouldUseDirectionPinOnlyWhenEnabled() {
        with(shifter()) {
            directionInput.setIncomingSignal(DigitalSignalFactory.error(BitWidth.BW_1), handler)
            checkShift(0x93UL, 2, 0x4CUL)
            shiftDirection = ShiftDirection.RIGHT
            checkShift(0x93UL, 2, 0x24UL)
            dynamicShiftDirection = true
            act(handler, createActorData(directionInput))
            assertTrue(resultPort.getOutgoingSignal()!!.hasError)
            directionInput.setIncomingSignal(DigitalSignalFactory.of(false), handler)
            checkShift(0x93UL, 2, 0x4CUL)
            directionInput.setIncomingSignal(DigitalSignalFactory.of(true), handler)
            checkShift(0x93UL, 2, 0x24UL)
        }
    }

    @Test
    fun shouldExtendSignOnlyOnArithmeticRightShifts() {
        with(shifter()) {
            mode = ShiftMode.ARITHMETIC
            checkShift(0x41UL, 1, 0x82UL)
            checkShift(0x81UL, 1, 2UL)
            shiftDirection = ShiftDirection.RIGHT
            checkShift(0x81UL, 2, 0xE0UL)
            checkShift(0x41UL, 2, 0x10UL)
        }
    }

    @Test
    fun shouldWrapRotationsAndSaturateShiftsBeyondWordWidth() {
        with(shifter(5)) {
            checkShift(17UL, 6, 0UL)
            mode = ShiftMode.ROTATE
            checkShift(17UL, 5, 17UL)
            checkShift(17UL, 6, 3UL)
            shiftDirection = ShiftDirection.RIGHT
            checkShift(17UL, 6, 24UL)
            mode = ShiftMode.ARITHMETIC
            checkShift(17UL, 6, 31UL)
        }
        with(shifter(1)) {
            checkShift(1UL, 1, 0UL)
            mode = ShiftMode.ROTATE
            checkShift(1UL, 1, 1UL)
        }
    }

    @Test
    fun shouldHandleFullWidthWords() {
        with(shifter(64)) {
            val top = 1UL shl 63
            checkShift(1UL, 63, top)
            mode = ShiftMode.ROTATE
            checkShift(top, 0, top)
            checkShift(2UL, 63, 1UL)
            shiftDirection = ShiftDirection.RIGHT
            checkShift(1UL, 63, 2UL)
            mode = ShiftMode.ARITHMETIC
            checkShift(top, 63, ULong.MAX_VALUE)
        }
    }
}
