package io.antarescircuit.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DividerTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    private fun divider(width: BitWidth = BitWidth.BW_8, high: Boolean = false, signed: Boolean = false) =
        Divider(width).apply {
            useHighDividend = high
            signedOperation = signed
            executionInitialize(handler)
            executionStart(handler)
        }

    private fun Divider.divide(a: Long, b: Long, hi: Long = 0) {
        fun word(value: Long) = DigitalSignalFactory.of(bitWidth, value.toULong() and bitWidth.maxValue)
        inputA.setIncomingSignal(word(a), handler)
        inputB.setIncomingSignal(word(b), handler)
        highDividend.setIncomingSignal(word(hi), handler)
        act(handler, createActorData(inputB))
    }

    private fun Divider.expect(q: Long?, r: Long) {
        fun word(value: Long) = DigitalSignalFactory.of(bitWidth, value.toULong() and bitWidth.maxValue)
        assertEquals(q?.let { word(it) } ?: DigitalSignalFactory.error(bitWidth), quotient.getOutgoingSignal())
        assertEquals(word(r), remainder.getOutgoingSignal())
    }

    @Test
    fun shouldPassThroughLowWordForZeroDivisorAtEveryWidth() {
        for (n in 1..32) {
            val width = BitWidth.of(n)
            val max = width.maxValue.toLong()
            for (signed in listOf(false, true)) {
                with(divider(width, high = true, signed = signed)) {
                    divide(max, 0, max)
                    expect(max, 0)
                    divide(0, 0, max)
                    expect(0, 0)
                }
            }
        }
    }

    @Test
    fun shouldIgnoreErroneousHighWordOnlyWhenUnused() {
        with(divider(high = true)) {
            divide(17, 0)
            highDividend.setIncomingSignal(DigitalSignalFactory.error(bitWidth), handler)
            act(handler, createActorData(highDividend))
            expect(17, 0)
            inputB.setIncomingSignal(DigitalSignalFactory.of(bitWidth, 5L), handler)
            act(handler, createActorData(inputB))
            assertTrue(quotient.getOutgoingSignal()!!.hasError)
            assertTrue(remainder.getOutgoingSignal()!!.hasError)
            useHighDividend = false
            act(handler, createActorData(inputB))
            expect(3, 2)
        }
    }

    @Test
    fun shouldTruncateTowardsZeroAndKeepDividendSignOnRemainder() {
        with(divider(signed = true)) {
            divide(17, 5)
            expect(3, 2)
            divide(-17, 5)
            expect(-3, -2)
            divide(17, -5)
            expect(-3, 2)
            divide(-17, -5)
            expect(3, -2)
            divide(-128, -1)
            expect(null, 0)
            useHighDividend = true
            divide(239, 5, 255)
            expect(-3, -2)
            divide(239, 5, 0)
            expect(47, 4)
        }
    }

    @Test
    fun shouldPreserveRemainderOnOverflowIncludingFullWidthDividends() {
        with(divider(high = true)) {
            divide(1, 2, 2)
            expect(null, 1)
            signedOperation = true
            divide(255, 2, 254)
            expect(-128, -1)
            divide(253, 2, 254)
            expect(null, -1)
        }
        with(divider(BitWidth.BW_32, high = true)) {
            divide(0xFFFFFFFFL, 0xFFFFFFFFL, 0xFFFFFFFEL)
            expect(0xFFFFFFFFL, 0xFFFFFFFEL)
            signedOperation = true
            divide(0, -1, 0x80000000L)
            expect(null, 0)
        }
    }

    @Test
    fun shouldCascadeFromHighToLowIncludingDivisionByZero() {
        val upper = divider()
        val lower = divider(high = true)
        for (b in listOf(7L, 0L)) {
            upper.divide(0x12, b)
            lower.divide(0x34, b, upper.remainder.getOutgoingSignal()!!.getValue().toLong())
            if (b == 0L) {
                upper.expect(0x12, 0)
                lower.expect(0x34, 0)
            } else {
                upper.expect(2, 4)
                lower.expect(0x99, 5)
            }
        }
    }

    @Test
    fun shouldAdjustAllWidthsThroughVisiblePins() {
        assertFailsWith<IllegalArgumentException> { Divider(BitWidth.of(33)) }
        with(Divider()) {
            assertFalse(adjustBitWidth(highDividend.portId, BitWidth.BW_4))
            assertFalse(adjustBitWidth(inputB.portId, BitWidth.of(33)))
            assertTrue(adjustBitWidth(remainder.portId, BitWidth.BW_5))
            for (port in listOf(inputA, inputB, highDividend, quotient, remainder)) {
                assertEquals(BitWidth.BW_5, port.bitWidth)
            }
        }
    }
}
