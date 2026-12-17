package io.antarescircuit.antares.model.signal

import io.antarescircuit.jabbah.draw.graphics.CompositeColor
import kotlin.math.pow
import kotlin.random.nextULong

/**
 * A [DigitalSignal] implementation containing only defined bits for faster execution than with [Word].
 */
class DefinedWord(
	override val bitWidth: BitWidth,
	longValue: ULong
) : DigitalSignal {

	companion object {

		/** Masks indexed by width, avoiding boxed map lookups on every construction. */
		private val BIT_WIDTH_MASKS = ULongArray(BitWidth.MAX + 1) { if (it == 64) ULong.MAX_VALUE else (1UL shl it) - 1UL }

		/** 32-bit masks indexed by width (0..32) to avoid ULong/BigInt operations on JS and 64-bit ops on Wasm. */
		private val INT_MASKS = IntArray(33) { if (it == 32) -1 else (1 shl it) - 1 }

		/** Hash shared with fully defined [Word]s, which compare equal to [DefinedWord]s. */
		internal fun hashOf(width: Int, value: ULong): Int = 31 * width + value.hashCode()

		private val ZERO = DefinedWord(BitWidth.BW_1, 0UL)
		private val ONE = DefinedWord(BitWidth.BW_1, 1UL)

		private val SMALL_WIDTH_VALUES: Array<Array<DefinedWord>?> = Array(9) { w ->
			when (w) {
				1 -> arrayOf(ZERO, ONE)
				in 2..8 -> {
					val bw = BitWidth.of(w)
					Array(1 shl w) { DefinedWord(bw, it.toULong()) }
				}
				else -> null
			}
		}

		/** Returns a [DefinedWord] with [value] masked to [bitWidth], shared for widths 1..8. */
		fun of(bitWidth: BitWidth, value: ULong): DefinedWord {
			if (bitWidth is BitWidthImpl) {
				val w = bitWidth.width
				if (w == 1) {
					return if ((value and 1UL) == 0UL) ZERO else ONE
				}
				if (w <= 8) {
					val masked = (value and BIT_WIDTH_MASKS[w]).toInt()
					return SMALL_WIDTH_VALUES[w]!![masked]
				}
			}
			return DefinedWord(bitWidth, value)
		}

		/** Returns a [DefinedWord] with [value] masked to [bitWidth], shared for widths 1..8, without ULong/BigInt ops for widths <= 32. */
		fun ofInt(bitWidth: BitWidth, value: Int): DefinedWord {
			val w = if (bitWidth is BitWidthImpl) bitWidth.width else bitWidth.width
			if (bitWidth is BitWidthImpl) {
				if (w == 1) {
					return if ((value and 1) == 0) ZERO else ONE
				}
				if (w <= 8) {
					return SMALL_WIDTH_VALUES[w]!![value and INT_MASKS[w]]
				}
			}
			return if (w <= 32) {
				DefinedWord(bitWidth, (value and INT_MASKS[w]).toUInt().toULong())
			} else {
				DefinedWord(bitWidth, value.toUInt().toULong())
			}
		}

		fun of(bitValue: Boolean): DefinedWord = if (bitValue) ONE else ZERO

		fun random(bitWidth: BitWidth): DefinedWord = DefinedWord(bitWidth, kotlin.random.Random.nextULong())
	}

	/** Cached integer bit width to avoid [BitWidth] interface dispatch on hot paths. */
	val bitWidthWidth: Int = if (bitWidth is BitWidthImpl) bitWidth.width else bitWidth.width

	val longValue: ULong = longValue.and(BIT_WIDTH_MASKS[bitWidthWidth])

	/** Low 32 bits as a native Int, avoiding ULong/BigInt boxing on JS and 64-bit ops on Wasm for widths <= 32. */
	val intValue: Int = this.longValue.toInt()

	/** ---- [Any] */

	override fun toString(): String = "$longValue"

	override fun equals(other: Any?): Boolean {
		if (this === other) return true
		if (other == null) return false
		if (other is DefinedWord) {
			if (bitWidthWidth != other.bitWidthWidth) return false
			return if (bitWidthWidth <= 32) intValue == other.intValue else longValue == other.longValue
		}
		if (other is Word) {
			return other.bitWidth.width == bitWidthWidth && other.toLong() == longValue
		}
		return false
	}

	override fun hashCode(): Int = hashOf(bitWidthWidth, longValue)

	/** ---- [DigitalSignal] */

	override val isFullyUndefined: Boolean get() = false

	override val isPartiallyUndefined: Boolean get() = false

	override val isZero: Boolean get() = if (bitWidthWidth <= 32) intValue == 0 else longValue == 0UL

	override val hasError: Boolean get() = false

	// Caches computed on first use. Plain nullable fields instead of lazy delegates, since a
	// DefinedWord is allocated for most simulation steps and the delegates cost several objects each.
	private var cachedBits: List<Bit>? = null
	private var cachedHex: String? = null
	private var cachedBinary: String? = null
	private var cachedColor: CompositeColor? = null

	override val bits: List<Bit> get() = cachedBits ?: List(bitWidth.width) { Bit.of(BitOperation.getBitAt(longValue, it)) }
		.also { cachedBits = it }

	override val hexString: String get() = cachedHex ?: BitOperation.longToHexPadded(longValue, bitWidth).also { cachedHex = it }

	override val binaryString: String get() =
		cachedBinary ?: BitOperation.longToBinaryPadded(longValue, bitWidth).also { cachedBinary = it }

	override val octalString: String get() = longValue.toString(8)

	override val decimalString: String get() = longValue.toString()

	override val color: CompositeColor get() = cachedColor ?: DigitalSignalColor.ofSignal(this).also { cachedColor = it }

	override fun not(): DigitalSignal =
		if (bitWidthWidth <= 32) ofInt(bitWidth, intValue.inv()) else of(bitWidth, longValue.inv())

	override fun and(signal: DigitalSignal): DigitalSignal {
		if (signal is DefinedWord) {
			return if (bitWidthWidth <= 32) ofInt(bitWidth, intValue and signal.intValue) else of(bitWidth, longValue and signal.longValue)
		}
		return signal.toLong()?.let { of(bitWidth, longValue.and(it)) } ?: Word.of(bitWidth, longValue).and(signal)
	}

	override fun and(value: ULong): DigitalSignal =
		of(bitWidth, this.longValue.and(value))

	override fun or(signal: DigitalSignal): DigitalSignal {
		if (signal is DefinedWord) {
			return if (bitWidthWidth <= 32) ofInt(bitWidth, intValue or signal.intValue) else of(bitWidth, longValue or signal.longValue)
		}
		return signal.toLong()?.let { of(bitWidth, longValue.or(it)) } ?: Word.of(bitWidth, longValue).or(signal)
	}

	override fun or(value: ULong): DigitalSignal =
		of(bitWidth, this.longValue.or(value))

	override fun bitAt(index: Int): Bit {
		if (index in 0..31) {
			return if ((intValue ushr index) and 1 != 0) Bit.True else Bit.False
		}
		return Bit.of(BitOperation.getBitAt(longValue, index))
	}

	override fun flip(index: Int): DigitalSignal {
		if (index !in 0 until bitWidthWidth) {
			return this
		}
		if (bitWidthWidth <= 32) {
			return ofInt(bitWidth, intValue xor (1 shl index))
		}
		val mask = 1UL.shl(index)
		return if (mask.and(longValue) == 0UL) {
			of(bitWidth, longValue.or(mask))
		} else {
			of(bitWidth, longValue.and(mask.inv()))
		}
	}

	override fun getSubword(subwordWidth: BitWidth, index: Int): DigitalSignal {
		val subWidth = if (subwordWidth is BitWidthImpl) subwordWidth.width else subwordWidth.width
		if (subWidth == bitWidthWidth && index == 0) {
			return this
		}
		val shift = subWidth * index
		if (bitWidthWidth <= 32 && subWidth <= 32) {
			if (shift >= 32) {
				return ofInt(subwordWidth, 0)
			}
			return ofInt(subwordWidth, (intValue ushr shift) and INT_MASKS[subWidth])
		}
		if (shift >= 64) {
			return of(subwordWidth, 0UL)
		}
		return of(subwordWidth, (longValue shr shift) and BIT_WIDTH_MASKS[subWidth])
	}

	override fun getSubwordValue(subwordWidth: BitWidth, index: Int): ULong {
		val subWidth = if (subwordWidth is BitWidthImpl) subwordWidth.width else subwordWidth.width
		val shift = subWidth * index
		if (shift >= 64) {
			return 0UL
		}
		return (longValue shr shift) and BIT_WIDTH_MASKS[subWidth]
	}

	override fun bitsAt(pos: Int, size: Int): ULong {
		if (pos < 0 || pos >= 64 || size <= 0) {
			return 0UL
		}
		return (longValue shr pos) and BIT_WIDTH_MASKS[size.coerceAtMost(BitWidth.MAX)]
	}

	override fun toInt(): Int = intValue

	override fun toLong(): ULong = longValue

	override fun asDefined(): DigitalSignal = this

	override fun replaceBy(replacement: Bit, filter: (Int, Bit) -> Boolean): DigitalSignal =
		Word.of(bitWidth, longValue).replaceBy(replacement, filter)

	override fun isConsistentWith(other: DigitalSignal?): Boolean {
		if (other == null) return false
		if (other is DefinedWord) {
			if (bitWidthWidth != other.bitWidthWidth) return false
			return if (bitWidthWidth <= 32) intValue == other.intValue else longValue == other.longValue
		}
		if (this.bitWidthWidth != other.bitWidth.width) {
			return false
		}
		if (other is Word) {
			return other.isConsistentWith(this)
		}
		return Word.of(bitWidth, longValue).isConsistentWith(this)
	}

	override fun defineSubword(subword: DigitalSignal, index: Int): DigitalSignal {
		// Everything already defined, nothing to change
		return this
	}

	override fun ofWidth(bitWidth: BitWidth): DigitalSignal =
		if (this.bitWidth == bitWidth) {
			this
		} else {
			of(bitWidth, longValue)
		}

	override fun withBit(index: Int, bit: Bit): DigitalSignal =
		if (bit.isDefined) {
			if (bitAt(index) == bit) {
				this
			} else {
				flip(index)
			}
		} else {
			Word.of(bitWidth, longValue).withBit(index, bit)
		}

	override fun getValue(): ULong = longValue

	override fun withSubwordValue(subword: DigitalSignal, index: Int): DigitalSignal {
		val subWidth = subword.bitWidth.width
		val minBitIndex = index * subWidth
		if (minBitIndex >= bitWidth.width) {
			return this
		}
		val subLong = if (subword is DefinedWord) subword.longValue else subword.toLong()
		if (subLong != null) {
			val effWidth = kotlin.math.min(subWidth, bitWidth.width - minBitIndex)
			val widthMask = BIT_WIDTH_MASKS[effWidth]
			val mask = widthMask shl minBitIndex
			val newValue = (longValue and mask.inv()) or ((subLong and widthMask) shl minBitIndex)
			return of(bitWidth, newValue)
		}
		return Word.of(bitWidth, longValue).withSubwordValue(subword, index)
	}

	override fun shiftLeft(bitCount: Int): DigitalSignal {
		if (bitCount <= 0) return this
		if (bitCount >= bitWidthWidth) {
			return if (bitWidthWidth <= 32) ofInt(bitWidth, 0) else of(bitWidth, 0UL)
		}
		return if (bitWidthWidth <= 32) {
			ofInt(bitWidth, intValue shl bitCount)
		} else {
			of(bitWidth, longValue shl bitCount)
		}
	}

	override fun shiftRight(bitCount: Int): DigitalSignal {
		if (bitCount <= 0) return this
		if (bitCount >= bitWidthWidth) {
			return if (bitWidthWidth <= 32) ofInt(bitWidth, 0) else of(bitWidth, 0UL)
		}
		return if (bitWidthWidth <= 32) {
			ofInt(bitWidth, intValue ushr bitCount)
		} else {
			of(bitWidth, longValue shr bitCount)
		}
	}

	override fun isAllOf(bit: Bit): Boolean =
		if (bit.isDefined) {
			if (bit.isSet) {
				longValue == bitWidth.maxValue
			} else {
				longValue == 0UL
			}
		} else {
			false
		}

	override fun nibbleToHexChar(index: Int): Char =
		BitOperation.hexDigit(getSubwordValue(BitWidth.BW_4, index).toLong())

	override fun add(other: UInt): DigitalSignal =
		of(bitWidth, longValue + other)

	override fun subtract(other: UInt): DigitalSignal =
		of(bitWidth, longValue - other)

	override fun multiply(other: UInt): DigitalSignal =
		of(bitWidth, longValue * other)

	override fun divide(other: ULong): DigitalSignal =
		if (other == 0UL) this else of(bitWidth, longValue / other)

	override fun mod(value: ULong): DigitalSignal =
		if (value == 0UL) of(bitWidth, 0UL) else of(bitWidth, longValue.mod(value))

	override fun isGreaterThan(value: ULong): Boolean = longValue > value

	override fun isGreaterEqualThan(value: ULong): Boolean = longValue >= value

	override fun isSmallerThan(value: ULong): Boolean = longValue < value

	override fun isSmallerEqualThan(value: ULong): Boolean = longValue <= value

	override fun power(exp: Byte): DigitalSignal =
		of(bitWidth, longValue.toDouble().pow(exp.toInt()).toULong())
}