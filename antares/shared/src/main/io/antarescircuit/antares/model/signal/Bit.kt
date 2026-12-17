package io.antarescircuit.antares.model.signal

import io.antarescircuit.antares.view.style.AntaresTheme
import io.antarescircuit.jabbah.draw.graphics.CompositeColor
import io.antarescircuit.jabbah.draw.style.Themes

/**
 * A [Bit] is the smallest unit of information in io.antarescircuit.antares.
 * In contrast to the classical binary nature of a bit, an Antares [Bit] can have an undefined state.
 * [Bit] is designed to be immutable.
 */
enum class Bit(private val value: Int) {
	Undefined(-1),
	Error(-2),
	False(0),
	True(1);

	companion object {
		const val ALL_UNDEFINED_CHAR = 'Z'
		const val SOME_UNDEFINED_CHAR = 'z'
		const val ERROR_CHAR = 'X'

		val WORD_UNDEFINED: DigitalSignal by lazy(LazyThreadSafetyMode.NONE) { Word.of(Undefined) }
		val WORD_ERROR: DigitalSignal by lazy(LazyThreadSafetyMode.NONE) { Word.of(Error) }
		val WORD_FALSE: DigitalSignal by lazy(LazyThreadSafetyMode.NONE) { DefinedWord.of(false) }
		val WORD_TRUE: DigitalSignal by lazy(LazyThreadSafetyMode.NONE) { DefinedWord.of(true) }

		fun of(value: Int): Bit {
			return when (value) {
				0 -> False
				1 -> True
				else -> throw IllegalArgumentException("value must be 0 or 1")
			}
		}

		fun of(value: Boolean): Bit = if (value) True else False

		fun of(char: Char): Bit {
			return when(char) {
				'0' -> False
				'1' -> True
				ALL_UNDEFINED_CHAR -> Undefined
				ERROR_CHAR -> Error
				else -> throw IllegalArgumentException("not a Bit character")
			}
		}

		fun random(): Bit = of(kotlin.random.Random.nextBoolean())

		/**
		 * Converts a [Int] to the first [length] [Bit]s of its binary representation, starting with
		 * the least-priority bit.
		 */
		fun listFromInt(value: Int, length: Int): List<Bit> = (0 until length).map { of(BitOperation.getBitAt(value.toULong(), it)) }

		fun listFromLong(value: ULong, length: Int): List<Bit> = (0 until length).map { of(BitOperation.getBitAt(value, it)) }
	}

	/** Checks whether this [Bit] has a defined value, i.e. whether it is not `null`.*/
	val isDefined: Boolean get() = value >= 0

	/** Checks whether this [Bit] is set, i.e. whether it has the value `1`.*/
	val isSet: Boolean get() = value == 1

	val isNotSet: Boolean get() = value == 0

	/**
	 * Returns the numerical value of this [Bit], i.e. either `0` or `1`.
	 * This property can only be accessed for defined [Bit]s.
	 * @throws NullPointerException if this [Bit] is undefined
	 */
	val numericalValue: Int get() = if (value >= 0) value else throw NullPointerException("Bit $this is not defined")

	val color: CompositeColor
		get() {
			return when (this) {
				Undefined -> Themes.get<AntaresTheme>().undefined
				Error -> Themes.get<AntaresTheme>().error
				False -> Themes.get<AntaresTheme>().zero
				True -> Themes.get<AntaresTheme>().one
			}
		}

	val asWord: DigitalSignal get() =
		when (this) {
			Undefined -> WORD_UNDEFINED
			Error -> WORD_ERROR
			False -> DefinedWord.of(false)
			True -> DefinedWord.of(true)
		}

	/** Returns the inverse of this [Bit].*/
	fun not(): Bit =
		when (this) {
			Undefined -> Undefined
			Error -> Error
			False -> True
			True -> False
		}

	fun and(bit: Bit): Bit = of(this.isSet && bit.isSet)

	fun or(bit: Bit): Bit = of(this.isSet || bit.isSet)

	/** Returns the inverse of this [Bit], if requested by the parameter.*/
	fun invert(invert: Boolean = true): Bit = if (invert) not() else this

	fun toHexString(): String = toString()

	fun toBinaryString(): String = toString()

	fun isConsistentWith(other: Bit): Boolean =
		this == Undefined || other == Undefined || this == other

	/** ---- [Any] */

	override fun toString(): String =
		when (this) {
			Undefined -> ALL_UNDEFINED_CHAR.toString()
			Error -> ERROR_CHAR.toString()
			False -> "0"
			True -> "1"
		}
}