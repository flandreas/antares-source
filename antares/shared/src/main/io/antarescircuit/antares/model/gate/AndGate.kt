package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.Bit.Error
import io.antarescircuit.antares.model.signal.Bit.False
import io.antarescircuit.antares.model.signal.Bit.True
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.graph.model.MultiSignalSource
import io.antarescircuit.jabbah.graph.model.Vertice

/** Performs a logical "AND" function with the current input signals of a [Vertice].*/
object AndCalculator : AbstractLogicGateCalculator() {

	override fun calculateWord(values: List<ULong>): ULong = values.reduce { a, b -> a and b }

	override fun calculateMultiBitFast(source: MultiSignalSource<DigitalSignal>): DigitalSignal? {
		val count = source.signalCount
		if (count == 0) return null
		val first = source.getSignal(1)
		var acc = if (first is DefinedWord) first.longValue else (first.toLong() ?: return null)
		for (i in 2..count) {
			val sig = source.getSignal(i)
			val v = if (sig is DefinedWord) sig.longValue else (sig.toLong() ?: return null)
			acc = acc and v
		}
		return DefinedWord.of(first.bitWidth, acc)
	}

	override fun calculateBit(input: Collection<DigitalSignal>, bitIndex: Int): Bit {
		var trueCount = 0
		input.forEach {
			@Suppress("NON_EXHAUSTIVE_WHEN")
			when (it.bitAt(bitIndex)) {
				True -> trueCount++
				Error -> return Error
				else -> {}
			}
		}
		return Bit.of(trueCount == input.size)
	}

	override fun calculateBit(input: MultiSignalSource<DigitalSignal>): Bit {
		var allTrue = true
		val count = input.signalCount
		for (i in 1..count) {
			val sig = input.getSignal(i)
			if (sig is DefinedWord) {
				if ((sig.longValue and 1UL) == 0UL) {
					allTrue = false
				}
			} else {
				@Suppress("NON_EXHAUSTIVE_WHEN")
				when (effectiveGateInputBit(sig.bitAt(0))) {
					True -> {}
					Error -> return Error
					else -> allTrue = false
				}
			}
		}
		return if (allTrue) True else False
	}
}