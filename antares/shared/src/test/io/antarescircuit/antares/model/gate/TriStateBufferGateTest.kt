package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.Bit.*
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.Port
import kotlin.test.Test
import kotlin.test.assertEquals

class TriStateBufferGateTest {

    private val signalHandler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
	private val positiveGate: TriStateBufferGate
	private val negativeGate: TriStateBufferGate

	init {
		AntaresTestRule.configure()
		positiveGate = TriStateBufferGate(BitWidth.BW_1, Logic.POSITIVE)
		negativeGate = TriStateBufferGate(BitWidth.BW_1, Logic.NEGATIVE)
	}

	private fun assertPositive(control: Bit, data: Bit, result: Bit) {
		positiveGate.getInput<DigitalSignal>("EN").setIncomingSignal(DigitalSignalFactory.of(control), signalHandler)
		positiveGate.getInput<DigitalSignal>(1).setIncomingSignal(DigitalSignalFactory.of(data), signalHandler)
		assertEquals(result, positiveGate.getOutput<DigitalSignal>().getOutgoingSignal()!!.bitAt(0))
	}

	private fun assertNegative(control: Bit, data: Bit, result: Bit) {
		negativeGate.getInput<DigitalSignal>("EN").setIncomingSignal(DigitalSignalFactory.of(control), signalHandler)
		negativeGate.getInput<DigitalSignal>(1).setIncomingSignal(DigitalSignalFactory.of(data), signalHandler)
		assertEquals(result, negativeGate.getOutput<DigitalSignal>().getOutgoingSignal()!!.bitAt(0))
	}

	@Test
	fun shouldFulfillPositiveLogicTruthTable() {
		CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs0

		assertPositive(False, False, Undefined)
		assertPositive(False, True, Undefined)
		assertPositive(False, Undefined, Undefined)
		assertPositive(False, Error, Undefined)

		assertPositive(True, False, False)
		assertPositive(True, True, True)
		assertPositive(True, Undefined, False)
		assertPositive(True, Error, Error)

		// Treat undefined control input according to CurrentUndefinedGateInputBehavior
		assertPositive(Undefined, False, Undefined)
		assertPositive(Undefined, True, Undefined)
		assertPositive(Undefined, Undefined, Undefined)
		assertPositive(Undefined, Error, Undefined)

		assertPositive(Error, False, Error)
		assertPositive(Error, True, Error)
		assertPositive(Error, Undefined, Error)
		assertPositive(Error, Error, Error)
	}

	@Test
	fun shouldFulfillNegativeLogicTruthTable() {
		CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs0

		assertNegative(False, False, False)
		assertNegative(False, True, True)
		assertNegative(False, Undefined, False)
		assertNegative(False, Error, Error)

		assertNegative(True, False, Undefined)
		assertNegative(True, True, Undefined)
		assertNegative(True, Undefined, Undefined)
		assertNegative(True, Error, Undefined)

		// Treat undefined control input according to CurrentUndefinedGateInputBehavior
		assertNegative(Undefined, False, False)
		assertNegative(Undefined, True, True)
		assertNegative(Undefined, Undefined, False)
		assertNegative(Undefined, Error, Error)

		assertNegative(Error, False, Error)
		assertNegative(Error, True, Error)
		assertNegative(Error, Undefined, Error)
		assertNegative(Error, Error, Error)
	}

	@Test
	fun shouldUseCustomGraphActorDataSignalsInsteadOfLivePorts() {
		val gate = TriStateBufferGate(BitWidth.BW_1, Logic.POSITIVE)
		// Live port values are False/False (disabled), while custom GraphActorData supplies True/True
		val customData = object : GraphActorData {
			override val changedPort: Port<*>? = gate.getEnablePort()
			override val isInput: Boolean = true
			override val immediatePort: Port<*>? = changedPort
			override val force: Boolean = false
			override fun dataToString(): String = "custom"
			@Suppress("UNCHECKED_CAST")
			override fun <T : Any> getSignal(portId: Int): T = DigitalSignalFactory.of(true) as T
		}

		gate.act(signalHandler, customData)

		assertEquals(DigitalSignalFactory.of(true), gate.getOutputPort().getOutgoingSignal())
	}

	@Test
	fun shouldPreserveWordFormattingForMultiBitDefinedInput() {
		val bw5 = BitWidth.of(5)
		val gate = TriStateBufferGate(bw5, Logic.POSITIVE)
		gate.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		gate.getInputPort().setIncomingSignal(DigitalSignalFactory.of(bw5, 16UL), signalHandler)

		val out = gate.getOutputPort().getOutgoingSignal()!!
		assertEquals("0", out.hexString)
	}
}
