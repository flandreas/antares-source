package io.antarescircuit.antares.model.signal

import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_16
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_2
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_3
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_5
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_6
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_8
import io.antarescircuit.antares.model.signal.DigitalSignalFactory.of
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.*
import io.antarescircuit.jabbah.base.module.BaseModule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DigitalSignalRepresentationTest {

	init {
		BaseModule.require()
	}

    @Test
    fun shouldInterpretTwosComplementAtEverySignalWidth() {
        for (width in BitWidth.PREDEFINED) {
            val sign = 1UL shl (width.width - 1)
            assertEquals("0", SIGNED.represent(of(width, 0UL)))
            assertEquals((sign - 1UL).toString(), SIGNED.represent(of(width, sign - 1UL)))
            assertEquals("-$sign", SIGNED.represent(of(width, sign)))
            assertEquals("-1", SIGNED.represent(of(width, width.maxValue)))
            assertEquals("-$sign".length, SIGNED.digitCount(width))
        }
        assertEquals("-1", SIGNED.represent(ULong.MAX_VALUE))
        assertEquals("255", DECIMAL.represent(of(BW_8, 255UL)))
        assertEquals(SIGNED, DigitalSignalRepresentation.withName("signed"))
    }

    @Test
    fun shouldPreserveNonNumericSignalsInSignedDecimal() {
        for (signal in listOf(DigitalSignalFactory.undefined(BW_8), DigitalSignalFactory.error(BW_8))) {
            assertEquals(DECIMAL.represent(signal), SIGNED.represent(signal))
            assertEquals(DECIMAL.signalAt(signal, 0), SIGNED.signalAt(signal, 0))
        }
    }

    @Test
    fun shouldReadAndEditSignedMagnitudeDigitsWithinRange() {
        val minimum = of(BW_8, 128UL)
        assertEquals(of(BW_4, 1UL), SIGNED.signalAt(minimum, 3))
        assertEquals(of(BW_4, 8L), SIGNED.signalAt(minimum, 0))
        assertEquals(of(BW_8, 129UL), SIGNED.withDigit(minimum, of(BW_4, 7L), 0))
        assertNull(SIGNED.withDigit(minimum, of(BW_4, 9L), 0))
        assertNull(SIGNED.withDigit(of(BW_8, 127UL), of(BW_4, 8L), 0))
        assertEquals(of(BW_8, 247UL), SIGNED.withDigit(of(BW_8, 9UL), of(true), 3))
        val minimum64 = of(BitWidth.of(64), 1UL shl 63)
        assertEquals(of(BW_4, 8L), SIGNED.signalAt(minimum64, 0))
        assertEquals(minimum64, SIGNED.withDigit(minimum64, of(BW_4, 8L), 0))
    }

	@Test
	fun shouldRepresentSignedDecimal() {
		assertEquals("0", SIGNED.represent(of(BW_4, 0)))
		assertEquals("1", SIGNED.represent(of(BW_4, 1)))
		// ...
		assertEquals("7", SIGNED.represent(of(BW_4, 7)))
		assertEquals("-8", SIGNED.represent(of(BW_4, 8)))
		assertEquals("-7", SIGNED.represent(of(BW_4, 9)))
		assertEquals("-6", SIGNED.represent(of(BW_4, 10)))
		// ...
		assertEquals("-2", SIGNED.represent(of(BW_4, 14)))
		assertEquals("-1", SIGNED.represent(of(BW_4, 15)))
	}

	@Test
	fun shouldRetrieveBinarySignalAt() {
		assertEquals(of(BW_1, 0L), BINARY.signalAt(of(BW_8, 0L), 0))
		assertEquals(of(BW_1, 0L), BINARY.signalAt(of(BW_8, 2L), 0))
		assertEquals(of(BW_1, 1L), BINARY.signalAt(of(BW_8, 2L), 1))
		assertEquals(of(BW_1, 1L), BINARY.signalAt(of(BW_8, 3L), 0))
		assertEquals(of(BW_1, 1L), BINARY.signalAt(of(BW_8, 3L), 1))
		assertEquals(of(BW_1, 1L), BINARY.signalAt(of(BW_8, 255L), 7))
		assertEquals(of(BW_1, 1L), BINARY.signalAt(of(BW_16, 256L), 8))
		assertEquals(of(BW_1, 0L), BINARY.signalAt(of(BW_16, 256L), 0))
	}

	@Test
	fun shouldRetrieveOctalSignalAt() {
		assertEquals(of(BW_3, 0L), OCTAL.signalAt(of(BW_8, 0L), 0))
		assertEquals(of(BW_3, 7L), OCTAL.signalAt(of(BW_8, 15L), 0))
		assertEquals(of(BW_3, 1L), OCTAL.signalAt(of(BW_8, 15L), 1))
	}

	@Test
	fun shouldRetrieveHexadecimalSignalAt() {
		assertEquals(of(BW_4, 1L), HEXADECIMAL.signalAt(of(BW_1, 1L), 0))
		assertEquals(of(BW_4, 0L), HEXADECIMAL.signalAt(of(BW_8, 0L), 0))
		assertEquals(of(BW_4, 15L), HEXADECIMAL.signalAt(of(BW_8, 15L), 0))
		assertEquals(of(BW_4, 0L), HEXADECIMAL.signalAt(of(BW_8, 16L), 0))
		assertEquals(of(BW_4, 1L), HEXADECIMAL.signalAt(of(BW_8, 16L), 1))
		assertEquals(of(BW_4, 15L), HEXADECIMAL.signalAt(of(BW_8, 255L), 0))
		assertEquals(of(BW_4, 15L), HEXADECIMAL.signalAt(of(BW_8, 255L), 1))
	}

	@Test
	fun shouldRetrieveDecimalSignalAt() {
		assertEquals(of(BW_1, 1L), DECIMAL.signalAt(of(BW_1, 1L), 0))
		assertEquals(of(BW_4, 3L), DECIMAL.signalAt(of(BW_8, 123L), 0))
		assertEquals(of(BW_4, 2L), DECIMAL.signalAt(of(BW_8, 123L), 1))
		assertEquals(of(BW_4, 1L), DECIMAL.signalAt(of(BW_8, 123L), 2))
	}

	@Test
	fun shouldRepresentBinarySignal() {
		assertEquals("0", BINARY.represent(of(false)))
		assertEquals("1", BINARY.represent(of(true)))
		assertEquals("10", BINARY.represent(of(BW_2, 2L)))
		assertEquals("1111", BINARY.represent(of(BW_4, 15L)))
	}

	@Test
	fun shouldRepresentHexadecimalSignal() {
		assertEquals("0", HEXADECIMAL.represent(of(BW_4, 0L)))
		assertEquals("1", HEXADECIMAL.represent(of(BW_4, 1L)))
		assertEquals("A", HEXADECIMAL.represent(of(BW_4, 10L)))
		assertEquals("10", HEXADECIMAL.represent(of(BW_8, 16L)))
		assertEquals("FF", HEXADECIMAL.represent(of(BW_8, 255L)))
	}

	@Test
	fun shouldRepresentHexadecimalValue() {
		assertEquals("0", HEXADECIMAL.represent(0UL))
		assertEquals("1", HEXADECIMAL.represent(1UL))
		assertEquals("A", HEXADECIMAL.represent(10UL))
		assertEquals("10", HEXADECIMAL.represent(16UL))
		assertEquals("FF", HEXADECIMAL.represent(255UL))
	}

	@Test
	fun shouldReplaceDecimalSubWord() {
		assertEquals(of(BW_8, 129L), DECIMAL.withDigit(of(BW_8, 123L), of(BW_4, 9L), 0))
		assertEquals(of(BW_8, 193L), DECIMAL.withDigit(of(BW_8, 123L), of(BW_4, 9L), 1))
	}

	@Test
	fun shouldReplaceDecimalUndefinedSubWord() {
		assertEquals(DigitalSignalFactory.undefined(BW_2), DECIMAL.withDigit(of(BW_2, 0), DigitalSignalFactory.undefined(BW_4), 0))
	}

	@Test
	fun shouldNotReplaceDecimalSubWordOutsideRange() {
		// Value 923 cannot be represented with 8 bit, outside range of 255
		assertNull(DECIMAL.withDigit(of(BW_8, 123L), of(BW_4, 9L), 2))
	}

	@Test
	fun shouldReplaceOctalSubWord() {
		assertEquals(of(BW_6, 23L), OCTAL.withDigit(of(BW_6, 15L), of(BW_3, 2L), 1))
	}

	@Test
	fun shouldTrimLeadingZeros() {
		assertEquals("0", BINARY.represent(of(BW_8, 0L)))
		assertEquals("1", BINARY.represent(of(BW_8, 1L)))
		assertEquals("0", HEXADECIMAL.represent(of(BW_8, 0L)))
		assertEquals("1", HEXADECIMAL.represent(of(BW_8, 1L)))
	}

	@Test
	fun shouldCalculateHexDigitCount() {
		assertEquals(1, HEXADECIMAL.digitCount(BW_1))
		assertEquals(1, HEXADECIMAL.digitCount(BW_2))
		assertEquals(1, HEXADECIMAL.digitCount(BW_3))
		assertEquals(1, HEXADECIMAL.digitCount(BW_4))
		assertEquals(2, HEXADECIMAL.digitCount(BW_5))
		assertEquals(2, HEXADECIMAL.digitCount(BW_8))
	}

	/** Regression test for GitHub bug #1143.*/
	@Test
	fun test1143() {
		val signal = DefinedWord(BW_1, 1UL)
		assertEquals("1", DECIMAL.represent(signal))
	}
}