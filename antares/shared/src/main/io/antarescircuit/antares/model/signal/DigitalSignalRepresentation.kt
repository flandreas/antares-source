package io.antarescircuit.antares.model.signal

import io.antarescircuit.jabbah.base.EnumProperty
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule
import kotlin.math.ceil

interface DigitalSignalRepresenter {

	/** Defines the [DigitalSignalRepresentation] in which a [DigitalSignalRepresenter] represents a [DigitalSignal]. */
	var signalRepresentation: DigitalSignalRepresentation
}

enum class DigitalSignalRepresentation(override val customName: String) : EnumProperty<DigitalSignalRepresentation> {

    BINARY("binary") {
	    override val prefix: String get() = "0b"
	    override val base: Int get() = 2
	    override val suffix: String get() = "b"
        override val bitCount: Int get() = 1
	    override val digitGroupSize: Int get() = 4
	    override fun digitCount(bitWidth: BitWidth): Int = bitWidth.width
        override fun represent(signal: DigitalSignal, properties: Any?): String = trimLeadingZeros(signal.binaryString)
		override fun represent(value: ULong): String = value.toString(2)
	    override fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal = signal.getSubword(BitWidth.of(bitCount), index)
        override fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal? = BitOperation.binaryDigitToWord(digit)
	    override fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal = word.withSubwordValue(digitWord, index)
    },

	OCTAL("octal") {
		override val prefix: String get() = "0o"
		override val base: Int get() = 8
		override val suffix: String get() = "o"
		override val bitCount: Int get() = 3
		override val digitGroupSize: Int get() = 4
		override fun digitCount(bitWidth: BitWidth): Int = ceil(bitWidth.width / 3.0).toInt()
		override fun represent(signal: DigitalSignal, properties: Any?): String = trimLeadingZeros(signal.octalString)
		override fun represent(value: ULong): String = value.toString(8)
		override fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal = signal.getSubword(BitWidth.of(bitCount), index)
		override fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal? = BitOperation.octalDigitToWord(bitWidth, digit)
		override fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal {
			return word.withSubwordValue(digitWord, index)
		}
	},

	DECIMAL("decimal") {
		override val prefix: String get() = "0d"
		override val base: Int get() = 10
		override val suffix: String get() = "d"
		override val bitCount: Int get() =  4
		override val digitGroupSize: Int get() = 3
		override fun digitCount(bitWidth: BitWidth): Int = bitWidth.maxValue.toString().length
		override fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal {
			val bitWidth = if (signal.bitWidth.width == BitWidth.BW_1.width) BitWidth.BW_1 else BitWidth.of(bitCount)
			val value = signal.toLong()
				?: return if (signal.isPartiallyUndefined) {
					DigitalSignalFactory.undefined(bitWidth)
				} else {
					DigitalSignalFactory.error(bitWidth)
				}
			val s = value.toString().padStart(index + 1, '0')
			return DigitalSignalFactory.of(bitWidth, (s[s.length - 1 - index].code - '0'.code).toLong())

		}
		override fun represent(signal: DigitalSignal, properties: Any?): String = trimLeadingZeros(signal.decimalString)
		override fun represent(value: ULong): String = value.toString()
		override fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal? = BitOperation.decimalDigitToWord(bitWidth, digit)
		override fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal? {
			return try {
				if (digitWord.hasError) {
					return DigitalSignalFactory.error(word.bitWidth)
				}
				if (digitWord.isPartiallyUndefined) {
					return DigitalSignalFactory.undefined(word.bitWidth)
				}
				var s = word.getValue().toString().padStart(index + 1, '0')
				val sIndex = s.length - 1 - index
				s = StringBuilder(s).also { it[sIndex] = digitWord.getValue().toString()[0] }.toString()
				val value = s.toULong()
				if (value <= word.bitWidth.maxValue) {
					DigitalSignalFactory.of(word.bitWidth, value)
				} else {
					null
				}
			} catch (_: Throwable) {
				// overflow or invalid
				null
			}
		}
	},

    /** Two's complement decimal, with a separate sign position above the magnitude digits. */
    SIGNED("signed") {
        override val prefix: String get() = DECIMAL.prefix
        override val suffix: String get() = DECIMAL.suffix
        override val base: Int get() = DECIMAL.base
        override val bitCount: Int get() = DECIMAL.bitCount
        override val digitGroupSize: Int get() = DECIMAL.digitGroupSize

        private fun signIndex(bitWidth: BitWidth): Int = (1UL shl (bitWidth.width - 1)).toString().length

        override fun digitCount(bitWidth: BitWidth): Int = signIndex(bitWidth) + 1

        private fun DigitalSignal.signedValue(): Long? {
            val value = toLong() ?: return null
            val shift = Long.SIZE_BITS - bitWidth.width
            return (value.toLong() shl shift) shr shift
        }

        // Unsigned subtraction also handles the magnitude of Long.MIN_VALUE.
        private fun Long.magnitude(): ULong = if (this < 0) 0UL - toULong() else toULong()

        override fun represent(signal: DigitalSignal, properties: Any?): String =
            signal.signedValue()?.toString() ?: signal.decimalString

        // Without an explicit signal width, use all 64 bits.
        override fun represent(value: ULong): String = value.toLong().toString()

        override fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal {
            val value = signal.signedValue() ?: return DECIMAL.signalAt(signal, index)
            if (index == signIndex(signal.bitWidth)) {
                return DigitalSignalFactory.of(BitWidth.of(bitCount), if (value < 0) 1UL else 0UL)
            }
            return DECIMAL.signalAt(DigitalSignalFactory.of(signal.bitWidth, value.magnitude()), index)
        }

        override fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal? = when (digit) {
            '-' -> DigitalSignalFactory.of(true)
            '+' -> DigitalSignalFactory.of(false)
            in '0'..'9', Bit.ALL_UNDEFINED_CHAR, Bit.ERROR_CHAR -> DECIMAL.digitToWord(bitWidth, digit)
            else -> null
        }

        override fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal? {
            val width = word.bitWidth
            if (digitWord.hasError) return DigitalSignalFactory.error(width)
            if (digitWord.isPartiallyUndefined) return DigitalSignalFactory.undefined(width)
            val digit = digitWord.getValue()
            val limit = 1UL shl (width.width - 1)
            val value = word.signedValue() ?: 0L
            var negative = value < 0
            var magnitude = value.magnitude()
            if (index == signIndex(width)) {
                if (digit > 1UL) return null
                negative = digit == 1UL
                // There is no negative zero. Start negative input at the closest negative value.
                if (negative && magnitude == 0UL) magnitude = 1UL
            } else {
                if (digit > 9UL || index !in 0 until signIndex(width)) return null
                val unsigned = DigitalSignalFactory.of(width, magnitude)
                magnitude = DECIMAL.withDigit(unsigned, digitWord, index)?.getValue() ?: return null
            }
            if (magnitude > (if (negative) limit else limit - 1UL)) return null
            return DigitalSignalFactory.of(width, if (negative) 0UL - magnitude else magnitude)
        }
    },

    HEXADECIMAL("hex") {
	    override val prefix: String get() = "0x"
	    override val base: Int get() = 16
	    override val suffix: String get() = "h"
	    override val bitCount: Int get() = 4
	    override val digitGroupSize: Int get() = 4
	    override fun digitCount(bitWidth: BitWidth): Int = ceil(bitWidth.width.toDouble() / bitCount).toInt()
	    override fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal = signal.getSubword(BitWidth.of(bitCount), index)
        override fun represent(signal: DigitalSignal, properties: Any?): String = trimLeadingZeros(signal.hexString)
		override fun represent(value: ULong): String = trimLeadingZeros(value.toHexString(HexFormat.UpperCase))
        override fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal? = BitOperation.hexDigitToWord(bitWidth, digit)
	    override fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal = word.withSubwordValue(digitWord, index)
    },

    FIXED_POINT("fixedPoint") {
	    override val prefix: String get() = ""
	    override val base: Int get() = 10
	    override val suffix: String get() = ""
	    override val bitCount: Int get() = 4
	    override val digitGroupSize: Int get() = 3

	    override fun digitCount(bitWidth: BitWidth): Int {
		    throw UnsupportedOperationException("not supported")
	    }

	    override fun represent(signal: DigitalSignal, properties: Any?): String =
			if (properties is FixedPointConfig) {
			    FixedPoint(properties, signal).toString()
		    } else {
			    "?"
		    }

		override fun represent(value: ULong): String = value.toString()

	    override fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal {
		    throw UnsupportedOperationException("not supported")
	    }

	    override fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal? {
		    throw UnsupportedOperationException("not supported")
	    }

	    override fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal? {
		    throw UnsupportedOperationException("not supported")
	    }
    };

    companion object {

	    const val BASE_KEY = "element.property.DigitalSignalRepresentation"

		const val PROP_DEFAULT_SIGNAL_REPRESENTATION = "antares.model.signal.defaultRepresentation"

        fun withName(customName: String): DigitalSignalRepresentation =
            entries.firstOrNull { it.customName == customName }
                ?: throw IllegalArgumentException("unknown DigitalSignalRepresentation $customName")

		fun getSystemDefault(properties: Properties = BaseModule.properties): DigitalSignalRepresentation =
			withName(properties.getString(PROP_DEFAULT_SIGNAL_REPRESENTATION))
    }

	abstract val prefix: String

	abstract val base: Int

	abstract val suffix: String

    /** Returns the number of [Bit]s needed to represent a single digit.*/
    abstract val bitCount: Int

	/** The number of digits in a group. Groups are separated by more space in UI visualizations.*/
    abstract val digitGroupSize: Int

    /** Returns the number of digits required to represent a signal of [bitWidth].*/
    abstract fun digitCount(bitWidth: BitWidth): Int

    /** Represents the specified [DigitalSignal] as a [String].*/
    abstract fun represent(signal: DigitalSignal, properties: Any? = null): String

	abstract fun represent(value: ULong): String

    /** Returns the sub-signal of a [DigitalSignal] at the specified digit index, where the least significant index is 0.*/
	abstract fun signalAt(signal: DigitalSignal, index: Int): DigitalSignal

    /**
     * Converts a single digit to the [DigitalSignal] with the corresponding length, or `null` if [digit] can't be represented
     * with the number of [Bit] available with [bitWidth], or if [digit] is an illegal character.
     */
    abstract fun digitToWord(bitWidth: BitWidth, digit: Char): DigitalSignal?

	/**
	 * Creates a copy of [word] and sets the specified [digitWord] in the copy.
	 *
	 * @param word the [DigitalSignal] to be changed
	 * @param digitWord the [DigitalSignal] to be set in the copy of [word]
	 * @param index the index of the replaced sub-word. For example, an 8-Bit word consists of
	 * two sub-words with index 0 (bits 0..3) and index 1 (bits 4..7). The size of the sub-word is defined
	 * by the bit count of [digitWord].
	 * @return the copied and adjusted [DigitalSignal], or `null` if replacement was not possible
	 */
	abstract fun withDigit(word: DigitalSignal, digitWord: DigitalSignal, index: Int): DigitalSignal?

    override fun toString(): String {
        return when (this) {
            BINARY -> Translations.getString("element.property.DigitalSignalRepresentation.binary")
            OCTAL -> Translations.getString("element.property.DigitalSignalRepresentation.octal")
            DECIMAL -> Translations.getString("element.property.DigitalSignalRepresentation.decimal")
            SIGNED -> Translations.getString("element.property.DigitalSignalRepresentation.signed")
            HEXADECIMAL -> Translations.getString("element.property.DigitalSignalRepresentation.hexadecimal")
            FIXED_POINT -> Translations.getString("element.property.DigitalSignalRepresentation.fixedPoint")
        }
    }

	protected fun trimLeadingZeros(representation: String): String =
		representation.trimStart('0').ifEmpty { "0" }
}
