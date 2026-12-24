package io.antarescircuit.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.DECIMAL
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.SIGNED
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MultiplierTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    private fun Multiplier.multiply(a: ULong, b: ULong, ci: ULong = 0UL): ULong {
        inputA.setIncomingSignal(DigitalSignalFactory.of(bitWidth, a), handler)
        inputB.setIncomingSignal(DigitalSignalFactory.of(bitWidth, b), handler)
        carryIn.setIncomingSignal(DigitalSignalFactory.of(bitWidth, ci), handler)
        act(handler, createActorData(inputA))
        val low = product.getOutgoingSignal()!!.getValue()
        if (!splitProduct) return low
        val high = carryOut.getOutgoingSignal()!!.getValue()
        return (high shl bitWidth.width) or low
    }

    @Test
    fun shouldPreserveAllProductBitsInEitherLayout() {
        for (n in 1..32) {
            val width = BitWidth.of(n)
            val max = width.maxValue
            val full = BitWidth.of(2 * n)
            for (split in listOf(false, true)) {
                with(Multiplier(width)) {
                    splitProduct = split
                    useCarryIn = true
                    executionInitialize(handler)
                    executionStart(handler)
                    assertEquals(if (split) width else full, product.bitWidth)
                    assertEquals(width, carryOut.bitWidth)
                    assertEquals(max * max + max, multiply(max, max, max))
                    signedOperation = true
                    val sign = 1UL shl (n - 1)
                    assertEquals(sign * sign, multiply(sign, sign))
                    assertEquals(0UL, multiply(max, max, max))
                    assertEquals(full.maxValue, multiply(0UL, 0UL, max))
                }
            }
        }
    }

    @Test
    fun shouldInterpretSignAndIgnoreDisabledCarryIn() {
        with(Multiplier()) {
            executionInitialize(handler)
            executionStart(handler)
            assertEquals(510UL, multiply(255UL, 2UL, 13UL))
            signedOperation = true
            assertEquals(0xFFFEUL, multiply(255UL, 2UL, 13UL))
            assertEquals(SIGNED, product.signalRepresentation)
            assertEquals("-2", product.signalRepresentation.represent(product.getOutgoingSignal()!!))
            splitProduct = true
            assertEquals(DECIMAL, product.signalRepresentation)
            assertEquals(DECIMAL, carryOut.signalRepresentation)
        }
    }

    @Test
    fun shouldPropagateCarryErrorsOnlyWhenEnabled() {
        with(Multiplier()) {
            splitProduct = true
            executionInitialize(handler)
            executionStart(handler)
            multiply(3UL, 4UL)
            carryIn.setIncomingSignal(DigitalSignalFactory.error(bitWidth), handler)
            act(handler, createActorData(carryIn))
            assertEquals(12UL, product.getOutgoingSignal()!!.getValue())
            useCarryIn = true
            act(handler, createActorData(carryIn))
            assertTrue(product.getOutgoingSignal()!!.hasError)
            assertTrue(carryOut.getOutgoingSignal()!!.hasError)
        }
    }

    @Test
    fun shouldCascadeTwoUnsignedStages() {
        val low = Multiplier().apply { splitProduct = true }
        val high = Multiplier().apply { useCarryIn = true }
        for (stage in listOf(low, high)) {
            stage.executionInitialize(handler)
            stage.executionStart(handler)
        }
        low.multiply(0x34UL, 0x56UL)
        val carry = low.carryOut.getOutgoingSignal()!!.getValue()
        assertEquals(0x11UL, carry)
        val upper = high.multiply(0x12UL, 0x56UL, carry)
        assertEquals(0x1234UL * 0x56UL, (upper shl 8) or low.product.getOutgoingSignal()!!.getValue())
    }

    @Test
    fun shouldInferOperandWidthsFromVisiblePinsOnly() {
        assertFailsWith<IllegalArgumentException> { Multiplier(BitWidth.of(33)) }
        with(Multiplier()) {
            assertFalse(adjustBitWidth(product.portId, BitWidth.BW_5))
            assertFalse(adjustBitWidth(inputA.portId, BitWidth.of(33)))
            assertFalse(adjustBitWidth(carryIn.portId, BitWidth.BW_4))
            assertFalse(adjustBitWidth(carryOut.portId, BitWidth.BW_4))
            assertTrue(adjustBitWidth(product.portId, BitWidth.of(64)))
            assertEquals(BitWidth.BW_32, inputB.bitWidth)
            splitProduct = true
            useCarryIn = true
            assertTrue(adjustBitWidth(carryIn.portId, BitWidth.BW_5))
            for (port in listOf(inputA, inputB, carryIn, product, carryOut)) {
                assertEquals(BitWidth.BW_5, port.bitWidth)
            }
        }
    }
}
