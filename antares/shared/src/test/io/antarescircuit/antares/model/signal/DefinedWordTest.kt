package io.antarescircuit.antares.model.signal

import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_8
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DefinedWordTest {

	@Test
	fun shouldBuild() {
		DefinedWord.of(BW_4, 3UL)
	}

	@Test
	fun shouldBeEqualToWord() {
		assertTrue(DefinedWord.of(BW_4, 3UL).equals(Word.of(BW_4, 3UL)))
	}

	@Test
	fun shouldNot() {
		assertEquals(DefinedWord(BW_4, 13UL), DefinedWord(BW_4, 2UL).not())
	}

	@Test
	fun shouldNot0() {
		assertEquals(DefinedWord(BW_1, 1UL), DefinedWord(BW_1, 0UL).not())
		assertEquals(1UL, DefinedWord(BW_1, 0UL).not().toLong())
	}

	@Test
	fun shouldAnd() {
		assertEquals(DefinedWord(BW_4, 2UL), DefinedWord(BW_4, 3UL).and(DefinedWord(BW_4, 6UL)))
	}

	@Test
	fun shouldOr() {
		assertEquals(DefinedWord(BW_4, 7UL), DefinedWord(BW_4, 3UL).or(DefinedWord(BW_4, 6UL)))
	}

	@Test
	fun shouldGetBits() {
		val bits = DefinedWord(BW_4, 3UL).bits
		assertEquals(4, bits.size)
		assertEquals(listOf(Bit.of(true), Bit.of(true), Bit.of(false), Bit.of(false)), bits)
	}

	@Test
	fun shouldGetHexString() {
		assertEquals("0A", DefinedWord(BW_8, 10UL).hexString)
	}

	@Test
	fun shouldGetBinaryString() {
		assertEquals("0101", DefinedWord(BW_4, 5UL).binaryString)
	}

	@Test
	fun shouldGetDecimalString() {
		assertEquals("5", DefinedWord(BW_4, 5UL).decimalString)
		assertEquals("1", DefinedWord(BW_1, 1UL).decimalString)
	}

	@Test
	fun shouldGetBitAt() {
		assertEquals(Bit.of(true), DefinedWord(BW_4, 3UL).bitAt(1))
	}

	@Test
	fun shouldFlip() {
		assertEquals(DefinedWord(BW_4, 1UL), DefinedWord(BW_4, 3UL).flip(1))
		assertEquals(DefinedWord(BW_4, 7UL), DefinedWord(BW_4, 3UL).flip(2))
	}

	@Test
	fun shouldShiftLeft() {
		assertEquals(DefinedWord(BW_4, 6UL), DefinedWord(BW_4, 3UL).shiftLeft(1))
	}

	@Test
	fun shouldShiftRight() {
		assertEquals(DefinedWord(BW_4, 1UL), DefinedWord(BW_4, 3UL).shiftRight(1))
	}

	@Test
	fun shouldAdd() {
		assertEquals(DefinedWord(BW_8, 10UL), DefinedWord(BW_8, 3UL).add(7U))
	}

	@Test
	fun shouldSubtract() {
		assertEquals(DefinedWord(BW_8, 4UL), DefinedWord(BW_8, 7UL).subtract(3U))
	}

	@Test
	fun shouldMultiply() {
		assertEquals(DefinedWord(BW_8, 21UL), DefinedWord(BW_8, 7UL).multiply(3U))
	}

	@Test
	fun shouldDivide() {
		assertEquals(DefinedWord(BW_8, 7UL), DefinedWord(BW_8, 21UL).divide(3U))
		assertEquals(DefinedWord(BW_8, 7UL), DefinedWord(BW_8, 22UL).divide(3U))
		assertEquals(DefinedWord(BW_8, 21UL), DefinedWord(BW_8, 21UL).divide(0U))
	}

	@Test
	fun shouldMod() {
		assertEquals(DefinedWord(BW_8, 2UL), DefinedWord(BW_8, 5UL).mod(3UL))
		assertEquals(DefinedWord(BW_8, 0UL), DefinedWord(BW_8, 5UL).mod(0UL))
	}

	@Test
	fun shouldBeGreaterThan() {
		assertTrue(DefinedWord(BW_8, 5UL).isGreaterThan(4UL))
		assertFalse(DefinedWord(BW_8, 5UL).isGreaterThan(6UL))
	}

	@Test
	fun shouldBeGreaterEqualThan() {
		assertTrue(DefinedWord(BW_8, 5UL).isGreaterEqualThan(5UL))
		assertTrue(DefinedWord(BW_8, 5UL).isGreaterEqualThan(4UL))
		assertFalse(DefinedWord(BW_8, 5UL).isGreaterEqualThan(6UL))
	}

	@Test
	fun shouldBeSmallerThan() {
		assertFalse(DefinedWord(BW_8, 5UL).isSmallerThan(4UL))
		assertTrue(DefinedWord(BW_8, 5UL).isSmallerThan(6UL))
	}

	@Test
	fun shouldBeSmallerEqualThan() {
		assertTrue(DefinedWord(BW_8, 5UL).isSmallerEqualThan(5UL))
		assertTrue(DefinedWord(BW_8, 5UL).isSmallerEqualThan(6UL))
		assertFalse(DefinedWord(BW_8, 5UL).isSmallerEqualThan(4UL))
	}

	@Test
	fun shouldGetSubword() {
		assertEquals(DefinedWord(BW_4, 12UL), DefinedWord(BW_8, 60UL).getSubword(BW_4, 0))
		assertEquals(DefinedWord(BW_4, 3UL), DefinedWord(BW_8, 60UL).getSubword(BW_4, 1))
	}

	@Test
	fun shouldGetSubword64() {
		val signal = DefinedWord(BitWidth.PREDEFINED[63], 12345678UL)
		assertEquals(64, signal.bitWidth.width)
		assertEquals(DefinedWord(BitWidth.PREDEFINED[63], 12345678UL), signal.getSubword(BitWidth.PREDEFINED[63], 0))
	}

	@Test
	fun shouldSetBit() {
		assertEquals(DefinedWord(BW_4, 11UL), DefinedWord(BW_4, 3UL).withBit(3, Bit.True))
		assertEquals(DefinedWord(BW_4, 2UL), DefinedWord(BW_4, 3UL).withBit(0, Bit.False))
	}

	@Test
	fun shouldCheckAllOf() {
		assertTrue(DefinedWord(BW_4, 15UL).isAllOf(Bit.True))
		assertFalse(DefinedWord(BW_4, 14UL).isAllOf(Bit.True))
		assertTrue(DefinedWord(BW_4, 0UL).isAllOf(Bit.False))
		assertFalse(DefinedWord(BW_4, 3UL).isAllOf(Bit.Undefined))
	}

	@Test
	fun shouldGetNibbleToHex() {
		assertEquals('F', DefinedWord(BW_8, 15UL).nibbleToHexChar(0))
		assertEquals('E', DefinedWord(BW_8, 239UL).nibbleToHexChar(1))
	}

	@Test
	fun shouldRaiseToThePower() {
		assertEquals(DefinedWord.of(BW_8, 27UL), DefinedWord.of(BW_8, 3UL).power(3))
	}

	@Test
	fun shouldNotBeEqualToOtherTypes() {
		assertFalse(DefinedWord.of(BW_8, 1UL).equals("1"))
	}

	@Test
	fun shouldShareCachedInstancesForOperationResults() {
		assertSame(DefinedWord.of(BW_8, 0xF0UL), DefinedWord.of(BW_8, 0x0FUL).not())
		assertSame(DefinedWord.of(BW_4, 0UL), DefinedWord.of(BW_4, 0x1FUL).and(0x10UL))
	}

	@Test
	fun shouldMaskValuesBeyondBitWidth() {
		assertEquals(0x0FUL, DefinedWord.of(BW_4, 0xFFUL).longValue)
		assertEquals(0x1UL, DefinedWord.of(BW_1, 3UL).longValue)
	}

	@Test
	fun shouldShiftToZeroAtOrAboveBitWidthAndKeepUnchangedForNonPositiveShifts() {
		val bw32 = BitWidth.of(32)
		val bw64 = BitWidth.of(64)

		val w64 = DigitalSignalFactory.ofBits(listOf(Bit.True) + List(63) { Bit.False })
		assertEquals(DefinedWord.of(bw64, 0UL), w64.shiftLeft(64))
		assertEquals(DefinedWord.of(bw64, 0UL), w64.shiftLeft(65))
		assertEquals(DefinedWord.of(bw64, 0UL), DefinedWord.of(bw64, 1UL shl 63).shiftRight(64))
		assertEquals(DefinedWord.of(bw64, 1UL), w64.shiftLeft(0))
		assertEquals(DefinedWord.of(bw64, 1UL), w64.shiftLeft(-1))
		assertEquals(DefinedWord.of(bw64, 1UL), w64.shiftRight(0))
		assertEquals(DefinedWord.of(bw64, 1UL), w64.shiftRight(-1))

		val w32 = DefinedWord.ofInt(bw32, 1)
		assertEquals(DefinedWord.ofInt(bw32, 0), w32.shiftLeft(32))
		assertEquals(DefinedWord.ofInt(bw32, 0), w32.shiftLeft(64))
		assertEquals(DefinedWord.ofInt(bw32, 0), DefinedWord.ofInt(bw32, Int.MIN_VALUE).shiftRight(32))
		assertEquals(DefinedWord.ofInt(bw32, 0x40000000), DefinedWord.ofInt(bw32, Int.MIN_VALUE).shiftRight(1))
		assertEquals(DefinedWord.ofInt(bw32, 1), w32.shiftLeft(0))
		assertEquals(DefinedWord.ofInt(bw32, 1), w32.shiftLeft(-1))

		val w4 = DefinedWord.ofInt(BW_4, 1)
		assertEquals(DefinedWord.ofInt(BW_4, 0), w4.shiftLeft(4))
		assertEquals(DefinedWord.ofInt(BW_4, 0), w4.shiftLeft(64))
		assertEquals(DefinedWord.ofInt(BW_4, 0), DefinedWord.ofInt(BW_4, 8).shiftRight(4))
		assertEquals(DefinedWord.ofInt(BW_4, 0), DefinedWord.ofInt(BW_4, 8).shiftRight(64))

		// Out-of-range flip must not wrap via JVM shift masking
		assertEquals(DefinedWord.of(bw64, 0UL), DefinedWord.of(bw64, 0UL).flip(64))
		assertEquals(DefinedWord.of(bw64, 0UL), DefinedWord.of(bw64, 0UL).flip(-1))
		assertEquals(DefinedWord.ofInt(bw32, 0), DefinedWord.ofInt(bw32, 0).flip(32))
		assertEquals(DefinedWord.ofInt(BW_4, 0), DefinedWord.ofInt(BW_4, 0).flip(64))
	}
}
