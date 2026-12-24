package io.antarescircuit.model.arithmetic

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth

class Adder(bitWidth: BitWidth = BitWidth.BW_8) : AbstractAdderSubtractor(bitWidth, BASE_KEY, "S") {

    companion object {
        const val BASE_KEY = "library.element.Adder"
    }

    val sum: DigitalPort get() = resultPort

    override fun calculateResult(a: ULong, b: ULong, ci: ULong): ULong = a + b + ci

    override fun calculateCarryOut(a: ULong, b: ULong, ci: ULong): Boolean {
        // Compare against the remaining range so carry also works at 64 bits.
        val remaining = bitWidth.maxValue - a
        return b > remaining || (ci == 1UL && b == remaining)
    }
}
