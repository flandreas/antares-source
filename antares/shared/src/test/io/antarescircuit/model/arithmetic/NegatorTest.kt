package io.antarescircuit.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.Test
import kotlin.test.assertEquals

class NegatorTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    private fun negator(width: BitWidth) = Negator(width).apply {
        executionInitialize(handler)
        executionStart(handler)
    }

    private fun Negator.negate(signal: DigitalSignal): DigitalSignal {
        input.setIncomingSignal(signal, handler)
        act(handler, createActorData(input))
        return output.getOutgoingSignal()!!
    }

    @Test
    fun shouldNegateSignedValuesAndWrapTheMinimumAtEveryWidth() {
        for (bits in 1..BitWidth.MAX) {
            val width = BitWidth.of(bits)
            val minimum = Long.MIN_VALUE shr (Long.SIZE_BITS - bits)
            val maximum = minimum.inv()
            with(negator(width)) {
                for (value in setOf(minimum, -maximum, -1L, 0L, maximum)) {
                    val expected = if (value == minimum) minimum else -value
                    val result = negate(DigitalSignalFactory.of(width, value))
                    assertEquals(expected, result.getSignedValue(), "Negating $value at $bits bits")
                }
            }
        }
    }

    @Test
    fun shouldPropagateErrorsAndRecover() {
        with(negator(BitWidth.BW_8)) {
            val error = DigitalSignalFactory.error(bitWidth)
            assertEquals(error, negate(error))
            assertEquals(DigitalSignalFactory.of(bitWidth, 25L), negate(DigitalSignalFactory.of(bitWidth, -25L)))
        }
    }
}
