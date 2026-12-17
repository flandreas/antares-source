package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Verifies that [AbstractLogicGate]'s fast paths match the base [AbstractLogicGateCalculator]
 * semantics across bit widths, width changes, negated inputs, parameterized widths, and undefined/error bits.
 */
class LogicGateFastPathParityTest {

	private lateinit var handler: ForwardSignalHandler

	@BeforeTest
	fun setup() {
		AntaresTestRule.configure()
		CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs0
		handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
	}

	@Test
	fun shouldMatchBaseWhenWideningInitializedOrGateWithNegatedNarrowInput() {
		val gate = NonUnaryLogicGate(NonUnaryLogicGateType.Or, PortCount.TWO, BitWidth.BW_4)
		gate.setNegateInput(2, true)
		gate.executionInitialize(handler)

		gate.getInput<DigitalSignal>(2).setIncomingSignal(DefinedWord.of(BitWidth.BW_4, 0xFUL), handler)
		gate.bitWidth = BitWidth.BW_8
		gate.getInput<DigitalSignal>(1).setIncomingSignal(DefinedWord.of(BitWidth.BW_8, 0x00UL), handler)

		val actual = gate.getOutput<DigitalSignal>().getOutgoingSignal()!!
		val expected = OrCalculator.calculateMultiBit(gate)
		assertEquals(DefinedWord.of(BitWidth.BW_8, 0x00UL), expected)
		assertEquals(expected, actual)
		assertEquals(expected.hexString, actual.hexString)
	}

	@Test
	fun shouldMatchBaseAcrossAllGatesWidthsNegationsAndSignalKinds() {
		val nonUnaryTypes = listOf(
			NonUnaryLogicGateType.And,
			NonUnaryLogicGateType.Or,
			NonUnaryLogicGateType.Xor,
			NonUnaryLogicGateType.Nand,
			NonUnaryLogicGateType.Nor,
			NonUnaryLogicGateType.Xnor,
		)
		val widths = listOf(
			BitWidth.BW_1,
			BitWidth.BW_2,
			BitWidth.BW_4,
			BitWidth.BW_5,
			BitWidth.BW_8,
			BitWidth.BW_16,
			BitWidth.BW_32,
			BitWidth.of(64),
			BitWidthExpression("W1", BitWidth.BW_1),
			BitWidthExpression("W5", BitWidth.BW_5),
		)

		for (type in nonUnaryTypes) {
			for (bw in widths) {
				for (neg1 in listOf(false, true)) {
					for (neg2 in listOf(false, true)) {
						val gate = NonUnaryLogicGate(type, PortCount.TWO, bw)
						gate.setNegateInput(1, neg1)
						gate.setNegateInput(2, neg2)
						gate.executionInitialize(handler)

						val samples = sampleSignals(bw)
						for (s1 in samples) {
							for (s2 in samples) {
								gate.getInput<DigitalSignal>(1).setIncomingSignal(s1, handler, force = true)
								gate.getInput<DigitalSignal>(2).setIncomingSignal(s2, handler, force = true)
								val actual = gate.getOutput<DigitalSignal>().getOutgoingSignal()!!
								val expected = baseCalculate(gate)
								assertEquals(expected, actual, "type=$type bw=$bw neg=($neg1,$neg2) s1=$s1 s2=$s2")
								assertEquals(expected.bitWidth, actual.bitWidth, "bw mismatch type=$type bw=$bw")
								assertEquals(expected.hexString, actual.hexString, "hex mismatch type=$type bw=$bw")
							}
						}
					}
				}
			}
		}

		// Unary gates (Not, Buffer)
		for (type in listOf(UnaryLogicGateType.Not, UnaryLogicGateType.Buffer)) {
			for (bw in widths) {
				for (neg1 in listOf(false, true)) {
					val gate = UnaryLogicGate(type, bw)
					gate.setNegateInput(1, neg1)
					gate.executionInitialize(handler)

					for (s1 in sampleSignals(bw)) {
						gate.getInput<DigitalSignal>(1).setIncomingSignal(s1, handler, force = true)
						val actual = gate.getOutput<DigitalSignal>().getOutgoingSignal()!!
						val expected = baseCalculate(gate)
						assertEquals(expected, actual, "type=$type bw=$bw neg=$neg1 s1=$s1")
						assertEquals(expected.bitWidth, actual.bitWidth, "bw mismatch type=$type bw=$bw")
						assertEquals(expected.hexString, actual.hexString, "hex mismatch type=$type bw=$bw")
					}
				}
			}
		}
	}

	private fun sampleSignals(bw: BitWidth): List<DigitalSignal> {
		val list = mutableListOf(
			DefinedWord.of(bw, 0UL),
			DefinedWord.of(bw, 1UL),
			DefinedWord.of(bw, bw.maxValue),
			DigitalSignalFactory.undefined(bw),
			DigitalSignalFactory.error(bw),
		)
		if (bw.width >= 4) {
			list.add(DefinedWord.of(bw, 0xAUL))
			// Include a narrower signal to cover mismatched-width inputs after widening
			list.add(DefinedWord.of(BitWidth.BW_2, 0x3UL))
			// Include a partially undefined Word
			val bits = MutableList(bw.width) { if (it == 0) Bit.Undefined else Bit.True }
			list.add(DigitalSignalFactory.ofBits(bits))
		}
		return list
	}

	private fun baseCalculate(gate: AbstractLogicGate): DigitalSignal {
		val calc = gate.gateType.calculator
		return if (gate.bitWidth.width == BitWidth.BW_1.width) {
			DigitalSignalFactory.of(calc.calculateBit(gate))
		} else {
			calc.calculateMultiBit(gate)
		}
	}
}
