package io.antarescircuit.antares.model.signal

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.gate.UnaryLogicGate
import io.antarescircuit.antares.model.gate.UnaryLogicGateType
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_5
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_8
import io.antarescircuit.antares.view.theme.AntaresThemes
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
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
	fun shouldPreserveBaseShiftAndWordFormattingSemantics() {
		val bw5 = BitWidth.of(5)
		val bw64 = BitWidth.of(64)

		// DefinedWord preserves Kotlin's masked 64-bit shift semantics (exposed via script interpreter)
		val dw64One = DefinedWord.of(bw64, 1UL)
		assertEquals(DefinedWord.of(bw64, 1UL), dw64One.shiftLeft(64))
		assertEquals(DefinedWord.of(bw64, 1UL shl 63), dw64One.shiftLeft(-1))
		assertEquals(DefinedWord.of(bw64, 1UL shl 63), DefinedWord.of(bw64, 1UL shl 63).shiftRight(64))
		assertEquals(DefinedWord.of(bw64, 1UL), DefinedWord.of(bw64, 1UL shl 63).shiftRight(-1))

		// DigitalSignalFactory.ofBits / of(words) / of(bw, hex) / ofMinimalBitWidth return Word,
		// preserving 5-bit value 16 formatting as hexString == "0" (not "10")
		val fiveBitsOf16 = DigitalSignalFactory.ofBits(listOf(Bit.False, Bit.False, Bit.False, Bit.False, Bit.True))
		assertEquals("0", fiveBitsOf16.hexString)
		assertEquals("0", DigitalSignalFactory.of(listOf(
			DigitalSignalFactory.of(BW_4, 0UL),
			DigitalSignalFactory.of(BW_1, 1UL)
		)).hexString)
		assertEquals("0", DigitalSignalFactory.of(bw5, "10").hexString)
		assertEquals("0", DigitalSignalFactory.ofMinimalBitWidth(16UL).hexString)
	}

	@Test
	fun shouldMatchBaseBehaviorAcrossGridOfWidthsValuesAndCounts() {
		val widths = listOf(1, 2, 3, 4, 5, 7, 8, 9, 15, 16, 31, 32, 33, 63, 64)
		val counts = listOf(-65, -64, -33, -32, -1, 0, 1, 3, 4, 7, 8, 31, 32, 33, 63, 64, 65)
		val baseMasks = ULongArray(65) { if (it == 64) ULong.MAX_VALUE else (1UL shl it) - 1UL }

		for (w in widths) {
			val bw = BitWidth.of(w)
			val mask = baseMasks[w]
			val sampleValues = listOf(
				0UL,
				1UL,
				16UL,
				mask shr 1,
				mask,
				0x80000000UL,
				0x55555555_55555555UL,
				0xAAAA_AAAA_AAAA_AAAAUL
			).map { it and mask }.distinct()

			for (v in sampleValues) {
				val dw = DefinedWord.of(bw, v)
				assertEquals(v, dw.longValue, "of($w, $v)")
				assertEquals(v == 0UL, dw.isZero, "isZero($w, $v)")
				assertEquals(v.toInt(), dw.toInt(), "toInt($w, $v)")
				assertEquals(v, dw.toLong(), "toLong($w, $v)")
				assertEquals((v.inv() and mask), dw.not().toLong(), "not($w, $v)")
				assertEquals(BitOperation.longToHexPadded(v, bw), dw.hexString, "hex($w, $v)")
				assertEquals(BitOperation.longToBinaryPadded(v, bw), dw.binaryString, "bin($w, $v)")

				if (w <= 32) {
					val dwInt = DefinedWord.ofInt(bw, v.toInt())
					assertEquals(dw, dwInt, "ofInt($w, $v)")
					assertEquals(dw.hashCode(), dwInt.hashCode(), "hashCode($w, $v)")
				}

				for (v2 in sampleValues) {
					val dw2 = DefinedWord.of(bw, v2)
					assertEquals(v == v2, dw == dw2, "equals($w, $v, $v2)")
					assertEquals(v and v2, dw.and(dw2).toLong(), "and($w, $v, $v2)")
					assertEquals(v or v2, dw.or(dw2).toLong(), "or($w, $v, $v2)")
				}

				for (c in counts) {
					assertEquals(Bit.of(BitOperation.getBitAt(v, c)), dw.bitAt(c), "bitAt($w, $v, $c)")

					val flipMask = 1UL shl c
					val expectedFlip = (if ((flipMask and v) == 0UL) v or flipMask else v and flipMask.inv()) and mask
					assertEquals(expectedFlip, dw.flip(c).toLong(), "flip($w, $v, $c)")

					assertEquals((v shl c) and mask, dw.shiftLeft(c).toLong(), "shl($w, $v, $c)")
					assertEquals((v shr c) and mask, dw.shiftRight(c).toLong(), "shr($w, $v, $c)")
				}

				for (subW in listOf(1, 2, 4, 8, 16, 32, 63)) {
					val subBw = BitWidth.of(subW)
					for (idx in listOf(-2, -1, 0, 1, 2, 3, 7, 8, 31, 32, 64)) {
						val expectedSub = if (subW == w && idx == 0) {
							v
						} else {
							val m = (BitOperation.power(subW.toByte()) - 1UL).shl(subW * idx)
							(v.and(m).shr(subW * idx)) and baseMasks[subW]
						}
						assertEquals(expectedSub, dw.getSubword(subBw, idx).toLong(), "getSubword($w, $v, $subW, $idx)")
						assertEquals(expectedSub, dw.getSubwordValue(subBw, idx), "getSubwordValue($w, $v, $subW, $idx)")
					}
				}

				for (pos in listOf(-1, 0, 1, 4, 31, 32, 63, 64)) {
					for (size in listOf(0, 1, 4, 8, 32, 63)) {
						val expectedBitsAt = v.and((BitOperation.power(size.toByte()) - 1UL).shl(pos)).shr(pos)
						assertEquals(expectedBitsAt, dw.bitsAt(pos, size), "bitsAt($w, $v, $pos, $size)")
					}
				}
			}
		}
	}

	@Test
	fun shouldNotCacheThemeColorsAcrossThemeSwitchForNonCachedWidths() {
		AntaresTestRule.configure()
		try {
			AntaresThemes.install("Winter")
			val winterZero5 = DefinedWord.of(BW_5, 0UL)
			assertEquals(0, winterZero5.color.foregroundColor.red)
			assertEquals(0, winterZero5.color.foregroundColor.green)
			assertEquals(0, winterZero5.color.foregroundColor.blue)

			AntaresThemes.install("Darcula")
			val darculaZero5 = DefinedWord.of(BW_5, 0UL)
			assertEquals(231, darculaZero5.color.foregroundColor.red)
			assertEquals(231, darculaZero5.color.foregroundColor.green)
			assertEquals(231, darculaZero5.color.foregroundColor.blue)

			val darculaZero5Int = DefinedWord.ofInt(BW_5, 0)
			assertEquals(231, darculaZero5Int.color.foregroundColor.red)
			assertEquals(231, darculaZero5Int.color.foregroundColor.green)
			assertEquals(231, darculaZero5Int.color.foregroundColor.blue)

			// BufferGate and TriStateBufferGate must also not carry stale Winter color into Darcula outputs
			val handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
			val buffer = UnaryLogicGate(UnaryLogicGateType.Buffer, BW_5)
			buffer.executionInitialize(handler)
			buffer.getInput<DigitalSignal>(1).setIncomingSignal(winterZero5, handler)
			val bufOut = buffer.getOutput<DigitalSignal>().getOutgoingSignal()!!
			assertEquals(231, bufOut.color.foregroundColor.red)

			val tri = TriStateBufferGate(BW_5, Logic.POSITIVE)
			tri.executionInitialize(handler)
			tri.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), handler)
			tri.getInputPort().setIncomingSignal(winterZero5, handler)
			val triOut = tri.getOutputPort().getOutgoingSignal()!!
			assertEquals(231, triOut.color.foregroundColor.red)
		} finally {
			AntaresThemes.install("Winter")
		}
	}
}
