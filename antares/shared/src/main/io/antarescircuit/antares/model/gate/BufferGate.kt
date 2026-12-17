package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.graph.model.MultiSignalSource

/**
 * Forwards an input signal unchanged to the output.
 */
object BufferCalculator : AbstractLogicGateCalculator() {

	override fun calculateWord(values: List<ULong>): ULong = values.first()

	override fun calculateGateFast(inputs: Array<DigitalPortImpl>, bitWidth: BitWidth): DigitalSignal? {
		val p0 = inputs[0]
		val s0 = p0.fastIncomingSignal as? DefinedWord ?: return null
		if (p0.logic == Logic.NEGATIVE) {
			return DefinedWord.ofInt(bitWidth, s0.intValue.inv())
		}
		return if (s0.bitWidth === bitWidth) s0 else DefinedWord.ofInt(bitWidth, s0.intValue)
	}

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
			return if ((sig.intValue and 1) != 0) Bit.True else Bit.False
		}
		return calculateOutputBit(sig.bitAt(0))
	}

	private fun calculateOutputBit(inputBit: Bit): Bit =
		when (inputBit) {
			Bit.Undefined -> CurrentUndefinedGateInputBehavior.value.definedBit
			else -> inputBit
		}
}

