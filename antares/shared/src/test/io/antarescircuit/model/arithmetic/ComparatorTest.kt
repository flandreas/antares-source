package io.antarescircuit.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.Test
import kotlin.test.assertEquals

class ComparatorTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    private fun comparator(bitWidth: BitWidth = BitWidth.BW_8, signed: Boolean = false) = Comparator(bitWidth, signed).apply {
        executionInitialize(handler)
        executionStart(handler)
    }

    private fun Comparator.checkComparison(a: Long, b: Long, greater: Boolean, equal: Boolean, smaller: Boolean) {
        inputA.setIncomingSignal(DigitalSignalFactory.of(bitWidth, a), handler)
        inputB.setIncomingSignal(DigitalSignalFactory.of(bitWidth, b), handler)
        act(handler, createActorData(inputA))
        val context = "A=$a, B=$b, width=${bitWidth.width}, signed=$signedOperation"
        assertEquals(DigitalSignalFactory.of(greater), outputGreater.getOutgoingSignal(), "> for $context")
        assertEquals(DigitalSignalFactory.of(equal), outputEqual.getOutgoingSignal(), "= for $context")
        assertEquals(DigitalSignalFactory.of(smaller), outputSmaller.getOutgoingSignal(), "< for $context")
    }

    @Test
    fun shouldOrderBoundaryValuesAtEveryBitWidth() {
        for (width in BitWidth.PREDEFINED) {
            // Shifting the limits avoids overflow when the sign bit is bit 63.
            val shift = Long.SIZE_BITS - width.width
            val min = Long.MIN_VALUE shr shift
            val max = Long.MAX_VALUE shr shift
            val values = setOf(min, min + 1, -1L, 0L, max - 1, max)
            for (signed in listOf(false, true)) {
                val cmp = comparator(width, signed)
                for (a in values) {
                    for (b in values) {
                        // All values fit the signed width, so widening preserves their unsigned order too.
                        val order = if (signed) a.compareTo(b) else a.toULong().compareTo(b.toULong())
                        cmp.checkComparison(a, b, greater = order > 0, equal = order == 0, smaller = order < 0)
                    }
                }
            }
        }
    }

    @Test
    fun shouldCompareOnlyBitsWithinTheSelectedWidth() {
        with(comparator(BitWidth.of(63), signed = true)) {
            checkComparison(Long.MIN_VALUE, 0, greater = false, equal = true, smaller = false)
            checkComparison(Long.MAX_VALUE, -1, greater = false, equal = true, smaller = false)
            bitWidth = BitWidth.of(BitWidth.MAX)
            checkComparison(Long.MIN_VALUE, 0, greater = false, equal = false, smaller = true)
            checkComparison(Long.MAX_VALUE, -1, greater = true, equal = false, smaller = false)
        }
    }

    @Test
    fun shouldPropagateErrorsFromEitherOperandAndRecover() {
        for (signed in listOf(false, true)) {
            with(comparator(BitWidth.of(BitWidth.MAX), signed)) {
                val error = DigitalSignalFactory.error(bitWidth)
                val zero = DigitalSignalFactory.falseValue(bitWidth)
                for ((a, b) in listOf(zero to error, error to zero, error to error)) {
                    inputA.setIncomingSignal(a, handler)
                    inputB.setIncomingSignal(b, handler)
                    act(handler, createActorData(inputA))
                    for (output in listOf(outputGreater, outputEqual, outputSmaller)) {
                        assertEquals(DigitalSignalFactory.error(BitWidth.BW_1), output.getOutgoingSignal())
                    }
                    checkComparison(0, 0, greater = false, equal = true, smaller = false)
                }
            }
        }
    }

    @Test
    fun shouldInterpretTheSameEightBitInputsAccordingToSignedOperation() {
        with(Comparator()) {
            executionInitialize(handler)
            executionStart(handler)
            // The eight-bit pattern for -25 is 231 when read as unsigned.
            checkComparison(20, -25, greater = false, equal = false, smaller = true)
            signedOperation = true
            checkComparison(20, -25, greater = true, equal = false, smaller = false)
        }
    }

    @Test
    fun checkUnsignedComparison() {
        for (bitWidth in BitWidth.PREDEFINED) {
            with(comparator(bitWidth)) {
                // A > B
                checkComparison(1, 0, greater = true, equal = false, smaller = false)
                // A = B
                checkComparison(0, 0, greater = false, equal = true, smaller = false)
                checkComparison(1, 1, greater = false, equal = true, smaller = false)
                // A < B
                checkComparison(0, 1, greater = false, equal = false, smaller = true)
            }
        }
    }

    @Test
    fun checkSignedComparison() {
        with(comparator(BitWidth.BW_4, signed = true)) {
            checkComparison(-1, 0, greater = false, equal = false, smaller = true)
            checkComparison(-8, 7, greater = false, equal = false, smaller = true)
            checkComparison(-1, -8, greater = true, equal = false, smaller = false)
        }
        with(comparator(BitWidth.BW_8, signed = true)) {
            checkComparison(5, -42, greater = true, equal = false, smaller = false)
            checkComparison(-17, -17, greater = false, equal = true, smaller = false)
        }
    }
}
