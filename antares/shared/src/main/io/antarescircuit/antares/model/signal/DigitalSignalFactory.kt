package io.antarescircuit.antares.model.signal

object DigitalSignalFactory {

	fun of(bitValue: Boolean): DigitalSignal = DefinedWord.of(bitValue)

	fun of(bit: Bit): DigitalSignal = if (bit.isDefined) DefinedWord.of(bit.isSet) else Word.of(bit)

	fun of(bitWidth: BitWidth, value: Long?): DigitalSignal =
		if (value != null) DefinedWord.of(bitWidth, value.toULong()) else Word.undefined(bitWidth)

	fun of(bitWidth: BitWidth, value: ULong?): DigitalSignal =
		if (value != null) DefinedWord.of(bitWidth, value) else Word.undefined(bitWidth)

	fun of(words: List<DigitalSignal>): DigitalSignal {
		var totalWidth = 0
		var acc = 0UL
		var allDefined = true
		for (i in 0 until words.size) {
			val word = words[i]
			val w = word.bitWidth.width
			if (totalWidth + w > BitWidth.MAX) {
				allDefined = false
				break
			}
			val v = if (word is DefinedWord) word.longValue else word.toLong()
			if (v == null) {
				allDefined = false
				break
			}
			acc = acc or (v shl totalWidth)
			totalWidth += w
		}
		if (allDefined && totalWidth > 0) {
			return DefinedWord.of(BitWidth.of(totalWidth), acc)
		}
		return Word.of(words)
	}

	fun of(bitWidth: BitWidth, hexValue: String): DigitalSignal {
		if (hexValue.all { it == Bit.ALL_UNDEFINED_CHAR }) {
			return Word.undefined(bitWidth)
		}
		return DefinedWord.of(bitWidth, BitOperation.hexToLong(hexValue))
	}

	fun ofBits(bits: List<Bit>): DigitalSignal {
		val size = bits.size
		if (size in 1..BitWidth.MAX) {
			var acc = 0UL
			var allDefined = true
			for (i in 0 until size) {
				when (bits[i]) {
					Bit.False -> {}
					Bit.True -> acc = acc or (1UL shl i)
					else -> {
						allDefined = false
						break
					}
				}
			}
			if (allDefined) {
				return DefinedWord.of(BitWidth.of(size), acc)
			}
		}
		return Word(bits)
	}

	fun ofMinimalBitWidth(value: ULong): DigitalSignal =
		DefinedWord.of(
			BitWidth.PREDEFINED.firstOrNull { it.maxValue >= value } ?: throw IllegalArgumentException(""),
			value
		)

	fun undefined(bitWidth: BitWidth): DigitalSignal = Word.undefined(bitWidth)

	fun error(bitWidth: BitWidth): DigitalSignal = Word.error(bitWidth)

	fun falseValue(bitWidth: BitWidth): DigitalSignal = DefinedWord.of(bitWidth, 0UL)

	fun trueValue(bitWidth: BitWidth): DigitalSignal = DefinedWord.of(bitWidth, bitWidth.maxValue)

	fun allOf(bitWidth: BitWidth, bit: Bit): DigitalSignal =
		if (bit.isDefined) {
			if (bit.isSet) DefinedWord.of(bitWidth, bitWidth.maxValue) else DefinedWord.of(bitWidth, 0UL)
		} else {
			Word.allOf(bitWidth, bit)
		}

	fun random(bitWidth: BitWidth): DigitalSignal = DefinedWord.random(bitWidth)
}