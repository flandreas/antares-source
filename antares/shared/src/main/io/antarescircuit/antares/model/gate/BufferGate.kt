package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.graph.model.MultiSignalSource

/**
 * Forwards an input signal unchanged to the output.
 */
object BufferCalculator : AbstractLogicGateCalculator() {

	override fun calculateWord(values: List<ULong>): ULong = values.first()

	override fun calculateMultiBitFast(source: MultiSignalSource<DigitalSignal>): DigitalSignal? {
		val first = source.getSignal(1)
		if (first is DefinedWord) return first
		val v = first.toLong() ?: return null
		return DefinedWord.of(first.bitWidth, v)
	}

	override fun calculateBit(input: Collection<DigitalSignal>, bitIndex: Int): Bit =
		calculateOutputBit(input.first().bitAt(bitIndex))

	override fun calculateBit(input: MultiSignalSource<DigitalSignal>): Bit {
		val sig = input.getSignal(1)
		if (sig is DefinedWord) {
			return if ((sig.longValue and 1UL) != 0UL) Bit.True else Bit.False
		}
		return calculateOutputBit(sig.bitAt(0))
	}

	private fun calculateOutputBit(inputBit: Bit): Bit =
		when (inputBit) {
			Bit.Undefined -> CurrentUndefinedGateInputBehavior.value.definedBit
			else -> inputBit
		}
}

