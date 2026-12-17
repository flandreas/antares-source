package io.antarescircuit.jabbah.base.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

const val TWO_PI: Double = 2.0 * PI
const val PI_2: Double = PI / 2.0
const val PI_4: Double = PI / 4.0
const val PI_6: Double = PI / 6.0
const val SIGMA: Double = 0.0000001
const val MILLION: Long = 1_000_000

private const val ROUND_PRECISION = 1000.0

/**
 * In absence of BigDecimal or String.format() on Kotlin multi-platform, this
 * method produces a [String] representation of a [Double] with 3 decimal places.
 * This can be used for serializing [Double]s to persistent representations.
 */
fun Double.formatRounded(precision: Double = ROUND_PRECISION): String =
	((this * precision).roundToInt() / precision).toDoubleString()

/**
 * Returns a [String] representation of a [Double] like the JVM's, with guaranteed decimal point and an `E` exponent,
 * which every platform can parse. On JS platforms, 100.0.toString() returns "100" and 1e-7.toString() "1e-7".
 */
fun Double.toDoubleString(): String {
	val s = toString()
	if (!isFinite()) return s
	val e = s.indexOfFirst { it == 'e' || it == 'E' }
	val mantissa = if (e < 0) s else s.substring(0, e)
	val decimal = if ('.' in mantissa) mantissa else "$mantissa.0"
	return if (e < 0) decimal else "${decimal}E${s.substring(e + 1).removePrefix("+")}"
}

fun Double.near(value: Double, tolerance: Double): Boolean = abs(this - value) <= tolerance

fun Double.near(value: Double): Boolean = abs(this - value) <= SIGMA

fun Float.near(value: Float, tolerance: Float): Boolean = abs(this - value) <= tolerance

fun Float.near(value: Float): Boolean = abs(this - value) <= SIGMA
