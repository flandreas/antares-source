package io.antarescircuit.model.arithmetic

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth

class Subtractor(bitWidth: BitWidth = BitWidth.BW_8) : AbstractAdderSubtractor(bitWidth, BASE_KEY, "D") {

    companion object {
        const val BASE_KEY = "library.element.Subtractor"
    }

    val difference: DigitalPort get() = resultPort

    override fun calculateResult(a: ULong, b: ULong, ci: ULong): ULong = a - b - ci

    override fun calculateCarryOut(a: ULong, b: ULong, ci: ULong): Boolean {
        // Avoid overflowing b + ci when b is the maximum 64-bit value.
        return a < b || (ci == 1UL && a == b)
    }
}
