package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.graph.model.MultiSignalSource
import io.antarescircuit.jabbah.graph.model.Vertice

/**
 * Performs a logical "XNOR" function with the current input signals of a [Vertice].
 */
object XnorCalculator : AbstractLogicGateCalculator() {

	override fun calculateWord(values: List<ULong>): ULong = XorCalculator.calculateWord(values).inv()

	override fun calculateGateFast(inputs: Array<DigitalPortImpl>, bitWidth: BitWidth): DigitalSignal? {
		val p0 = inputs[0]
		val s0 = p0.fastIncomingSignal as? DefinedWord ?: return null
		if (s0.bitWidth !== bitWidth) return null
		var acc = if (p0.logic == Logic.NEGATIVE) s0.intValue.inv() else s0.intValue
		for (i in 1 until inputs.size) {
			val p = inputs[i]
			val s = p.fastIncomingSignal as? DefinedWord ?: return null
			if (s.bitWidth !== bitWidth) return null
			val v = if (p.logic == Logic.NEGATIVE) s.intValue.inv() else s.intValue
			acc = acc xor v
		}
		return DefinedWord.ofInt(bitWidth, acc.inv())
	}

	override fun calculateMultiBitFast(source: MultiSignalSource<DigitalSignal>): DigitalSignal? {
		val count = source.signalCount
		if (count == 0) return null
		val first = source.getSignal(1)
		var acc = if (first is DefinedWord) first.longValue else (first.toLong() ?: return null)
		for (i in 2..count) {
			val sig = source.getSignal(i)
			val v = if (sig is DefinedWord) sig.longValue else (sig.toLong() ?: return null)
			acc = acc xor v
		}
		return DefinedWord.of(first.bitWidth, acc.inv())
	}

	override fun calculateBit(input: Collection<DigitalSignal>, bitIndex: Int): Bit =
		XorCalculator.calculateBit(input, bitIndex).not()

	override fun calculateBit(input: MultiSignalSource<DigitalSignal>): Bit =
		XorCalculator.calculateBit(input).not()
}