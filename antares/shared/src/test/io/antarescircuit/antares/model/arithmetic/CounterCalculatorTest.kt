package io.antarescircuit.antares.model.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import kotlin.test.Test
import kotlin.test.assertEquals

class CounterCalculatorTest : AbstractCounterTest() {

	private var counter: Counter

	init {
		AntaresTestRule.configure()
		counter = Counter()
		configureInputs()
	}


	@Test
	fun shouldPublishMasterSlaveCountOnlyOnFallingEdge() {
		counter.masterSlave = true
		repeat(3) { index ->
			setControl(counter.clockInput, true)
			assertEquals(index.toULong(), counter.value)
			assertDataOutput(counter, index.toULong())
			setControl(counter.clockInput, false)
			assertEquals((index + 1).toULong(), counter.value)
			assertDataOutput(counter, (index + 1).toULong())
		}
	}

	@Test
	fun shouldBufferMasterSlaveLoadAndSampleControlsOnFirstEdge() {
		counter = Counter(BitWidth.BW_8, BranchCount.BC_2)
		configureInputs()
		counter.masterSlave = true
		setControl(counter.loadCountInput, true)
		setData(0xA5UL)
		setControl(counter.clockInput, true)
		assertEquals(0UL, counter.value)
		assertDataOutput(counter, 0UL)
		setData(0x3CUL)
		setControl(counter.loadCountInput, false)
		setControl(counter.upDownInput, false)
		setControl(counter.clockInput, false)
		assertEquals(0xA5UL, counter.value)
		assertDataOutput(counter, 0xA5UL)
		setControl(counter.clockInput, true)
		setControl(counter.upDownInput, true)
		setControl(counter.clockInput, false)
		assertDataOutput(counter, 0xA4UL)
	}

	@Test
	fun shouldReverseMasterSlaveEdgesWithNegativeClockLogic() {
		counter.masterSlave = true
		counter.clockLogic = Logic.NEGATIVE
		setControl(counter.clockInput, true)
		assertDataOutput(counter, 0UL)
		setControl(counter.clockInput, false)
		assertEquals(0UL, counter.value)
		assertDataOutput(counter, 0UL)
		setControl(counter.clockInput, true)
		assertEquals(1UL, counter.value)
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun shouldResetBothMasterSlaveStagesAsynchronously() {
		counter.masterSlave = true
		clockTick()
		assertDataOutput(counter, 1UL)
		setControl(counter.clockInput, true)
		setControl(counter.resetInput, true)
		assertEquals(0UL, counter.value)
		assertDataOutput(counter, 0UL)
		setControl(counter.resetInput, false)
		setControl(counter.clockInput, false)
		assertDataOutput(counter, 0UL)
		clockTick()
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun shouldClearPendingMasterSlaveValueWhenExecutionInitializes() {
		counter.masterSlave = true
		clockTick()
		setControl(counter.clockInput, true)
		counter.executionInitialize(signalHandler)
		configureInputs()
		assertDataOutput(counter, 0UL)
		setControl(counter.clockInput, false)
		assertEquals(0UL, counter.value)
		assertDataOutput(counter, 0UL)
		clockTick()
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun shouldDelayMasterSlaveCarryAndRolloverUntilSecondEdge() {
		counter.masterSlave = true
		counter.maximumValue = 1UL
		setControl(counter.clockInput, true)
		assertCarryOutput(counter, false)
		setControl(counter.clockInput, false)
		assertCarryOutput(counter, true)
		setControl(counter.clockInput, true)
		assertEquals(1UL, counter.value)
		assertCarryOutput(counter, true)
		setControl(counter.clockInput, false)
		assertDataOutput(counter, 0UL)
		assertCarryOutput(counter, false)
		setControl(counter.upDownInput, false)
		clockTick()
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun shouldKeepPendingMasterSlaveValueHiddenWhenOutputsAreEnabled() {
		counter.masterSlave = true
		setOutputEnableLevel(counter, false)
		setControl(counter.clockInput, true)
		assertUndefinedDataOutput(counter)
		setOutputEnableLevel(counter, true)
		assertDataOutput(counter, 0UL)
		setOutputEnableLevel(counter, false)
		setControl(counter.clockInput, false)
		assertEquals(1UL, counter.value)
		assertUndefinedDataOutput(counter)
		setOutputEnableLevel(counter, true)
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun shouldCountUpWithOnlyClockDriven() {
		counter = Counter()
		counter.executionInitialize(signalHandler)
		counter.executionStart(signalHandler)
		assertDataOutput(counter, 0UL)

		repeat(3) { clockTick() }

		assertDataOutput(counter, 3UL)
	}

	@Test
	fun shouldCountForward() {
		repeat(3) { clockTick() }

		assertDataOutput(counter, 3UL)
	}

	@Test
	fun shouldCountRollover() {
		repeat(15) { clockTick() }
		assertDataOutput(counter, 15UL)
		assertCarryOutput(counter, true)
		clockTick()
		assertDataOutput(counter, 0UL)
		assertCarryOutput(counter, false)
	}

	@Test
	fun shouldCountWithBranchCount() {
		counter = Counter(BitWidth.BW_4, BranchCount.BC_2)
		configureInputs()

		repeat(5) { clockTick() }

		assertDataOutput(counter, 5UL)
	}

	@Test
	fun outputShouldBeUndefinedWhenPositiveDisabled() {
		setOutputEnableLevel(counter, false)
		clockTick()
		assertUndefinedDataOutput(counter)

		setOutputEnableLevel(counter, true)
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun outputShouldBeUndefinedWhenNegativeDisabled() {
		counter.enableOutputLogic = Logic.NEGATIVE
		setOutputEnableLevel(counter, true)
		clockTick()
		assertUndefinedDataOutput(counter)

		setOutputEnableLevel(counter, false)
		assertDataOutput(counter, 1UL)
	}

	@Test
	fun shouldResetAsynchronouslyAndHoldZeroWhileResetIsAsserted() {
		repeat(3) { clockTick() }
		setControl(counter.resetInput, true)
		assertDataOutput(counter, 0UL)
		setControl(counter.loadCountInput, true)
		setData(9UL)
		clockTick()
		assertDataOutput(counter, 0UL)
		setControl(counter.resetInput, false)
		assertDataOutput(counter, 0UL)
		clockTick()
		assertDataOutput(counter, 9UL)
	}

	@Test
	fun shouldWrapAtConfiguredMaximumInBothDirections() {
		counter.maximumValue = 5UL
		repeat(5) { clockTick() }
		assertDataOutput(counter, 5UL)
		assertCarryOutput(counter, true)
		clockTick()
		assertDataOutput(counter, 0UL)
		assertCarryOutput(counter, false)
		setControl(counter.upDownInput, false)
		clockTick()
		assertDataOutput(counter, 5UL)
		clockTick()
		assertDataOutput(counter, 4UL)
	}

	@Test
	fun shouldRemainZeroWithZeroMaximum() {
		counter.maximumValue = 0UL
		clockTick()
		assertDataOutput(counter, 0UL)
		assertCarryOutput(counter, true)
		setControl(counter.upDownInput, false)
		clockTick()
		assertDataOutput(counter, 0UL)
	}

	@Test
	fun shouldApplyNegativeDirectionLogic() {
		counter.upDownLogic = Logic.NEGATIVE
		clockTick()
		assertDataOutput(counter, 15UL)
		setControl(counter.upDownInput, false)
		clockTick()
		assertDataOutput(counter, 0UL)
	}

	@Test
	fun shouldLoadOnlyOnActiveClockEdgeAndThenResumeCounting() {
		counter = Counter(BitWidth.BW_8, BranchCount.BC_2)
		configureInputs()
		setData(0xA5UL)
		setControl(counter.loadCountInput, true)
		assertEquals(0UL, counter.value)
		setControl(counter.clockInput, true)
		assertDataOutput(counter, 0xA5UL)
		setData(0x3CUL)
		assertDataOutput(counter, 0xA5UL)
		setControl(counter.clockInput, false)
		assertDataOutput(counter, 0xA5UL)
		setControl(counter.clockInput, true)
		assertDataOutput(counter, 0x3CUL)
		setControl(counter.clockInput, false)
		setControl(counter.loadCountInput, false)
		clockTick()
		assertDataOutput(counter, 0x3DUL)
	}

	@Test
	fun shouldLoadWithNegativeLoadLogicOnFallingClockEdge() {
		counter.clockLogic = Logic.NEGATIVE
		counter.loadCountLogic = Logic.NEGATIVE
		setData(10UL)
		setControl(counter.clockInput, true)
		assertEquals(0UL, counter.value)
		setControl(counter.clockInput, false)
		assertDataOutput(counter, 10UL)
		setControl(counter.loadCountInput, true)
		clockTick()
		assertDataOutput(counter, 11UL)
	}

	@Test
	fun shouldCountWhileOutputsAreDisabled() {
		setOutputEnableLevel(counter, false)
		setControl(counter.loadCountInput, true)
		setData(12UL)
		clockTick()
		assertUndefinedDataOutput(counter)
		setControl(counter.loadCountInput, false)
		clockTick()
		setOutputEnableLevel(counter, true)
		assertDataOutput(counter, 13UL)
	}

	@Test
	fun shouldWrapFull64BitRangeWithoutOverflow() {
		counter = Counter(BitWidth.of(64), BranchCount.BC_2)
		configureInputs()
		clockTick()
		assertDataOutput(counter, 1UL)
		setControl(counter.loadCountInput, true)
		setData(ULong.MAX_VALUE)
		clockTick()
		assertDataOutput(counter, ULong.MAX_VALUE)
		assertCarryOutput(counter, true)
		setControl(counter.loadCountInput, false)
		clockTick()
		assertDataOutput(counter, 0UL)
		setControl(counter.upDownInput, false)
		clockTick()
		assertDataOutput(counter, ULong.MAX_VALUE)
	}

	@Test
	fun shouldLoadAndWrapWithSingleFullWidthBranch() {
		for (bitWidth in listOf(BitWidth.BW_1, BitWidth.BW_8, BitWidth.of(64))) {
			counter = Counter(bitWidth, BranchCount.BC_1)
			configureInputs()
			setControl(counter.loadCountInput, true)
			setData(bitWidth.maxValue)
			clockTick()
			assertEquals(bitWidth.maxValue, counter.value)
			assertDataOutput(counter, bitWidth.maxValue)
			assertCarryOutput(counter, true)
			setControl(counter.loadCountInput, false)
			clockTick()
			assertDataOutput(counter, 0UL)
			assertCarryOutput(counter, false)
			setControl(counter.upDownInput, false)
			clockTick()
			assertDataOutput(counter, bitWidth.maxValue)
			setOutputEnableLevel(counter, false)
			assertUndefinedDataOutput(counter)
			setOutputEnableLevel(counter, true)
			assertDataOutput(counter, bitWidth.maxValue)
		}
	}

	@Test
	fun shouldSampleLoadInputsWhenClockArrives() {
		setControl(counter.loadCountInput, true)
		setData(6UL)
		counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		val data = counter.createActorData(counter.clockInput)
		setData(9UL)
		setControl(counter.loadCountInput, false)
		counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		Counter.CALCULATOR.calculate(counter, data, signalHandler)
		assertDataOutput(counter, 6UL)
	}

	@Test
	fun shouldInhibitCountingAndLoadingWithEitherEnableLogicAndClockEdge() {
		for (enableLogic in Logic.entries) {
			for (clockLogic in Logic.entries) {
				counter = Counter()
				configureInputs()
				counter.enableInputLogic = enableLogic
				counter.clockLogic = clockLogic
				val assertedLevel = enableLogic == Logic.POSITIVE
				setControl(counter.enableInput, assertedLevel)
				clockTick()
				assertDataOutput(counter, 1UL)
				setControl(counter.enableInput, !assertedLevel)
				clockTick()
				assertDataOutput(counter, 1UL)
				setControl(counter.loadCountInput, true)
				setData(9UL)
				clockTick()
				assertDataOutput(counter, 1UL)
				setControl(counter.enableInput, assertedLevel)
				assertDataOutput(counter, 1UL)
				clockTick()
				assertDataOutput(counter, 9UL)
			}
		}
	}

	@Test
	fun shouldResetAndChangeOutputEnableWhileClockInputIsDisabled() {
		counter.maximumValue = 1UL
		clockTick()
		setControl(counter.enableInput, true)
		clockTick()
		assertDataOutput(counter, 1UL)
		assertCarryOutput(counter, true)
		setOutputEnableLevel(counter, false)
		assertUndefinedDataOutput(counter)
		assertCarryOutput(counter, true)
		setOutputEnableLevel(counter, true)
		assertDataOutput(counter, 1UL)
		setControl(counter.resetInput, true)
		assertDataOutput(counter, 0UL)
		assertCarryOutput(counter, false)
		setControl(counter.resetInput, false)
		clockTick()
		assertDataOutput(counter, 0UL)
	}

	@Test
	fun shouldSampleInputEnableWhenClockArrives() {
		for (enabledOnArrival in listOf(false, true)) {
			counter = Counter()
			configureInputs()
			setControl(counter.enableInput, !enabledOnArrival)
			counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
			val data = counter.createActorData(counter.clockInput)
			setControl(counter.enableInput, enabledOnArrival)
			Counter.CALCULATOR.calculate(counter, data, signalHandler)
			assertDataOutput(counter, if (enabledOnArrival) 1UL else 0UL)
		}
	}

	@Test
	fun shouldCompleteEnabledMasterSlavePulseThenInhibitFurtherPulses() {
		counter.masterSlave = true
		setControl(counter.clockInput, true)
		setControl(counter.enableInput, true)
		setControl(counter.clockInput, false)
		assertDataOutput(counter, 1UL)
		clockTick()
		assertDataOutput(counter, 1UL)
		setControl(counter.loadCountInput, true)
		setData(9UL)
		clockTick()
		assertDataOutput(counter, 1UL)
		setControl(counter.enableInput, false)
		clockTick()
		assertDataOutput(counter, 9UL)
	}

	private fun configureInputs() {
		counter.enableOutputLogic = Logic.POSITIVE
		counter.upDownLogic = Logic.POSITIVE
		counter.loadCountLogic = Logic.POSITIVE
		counter.resetInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		counter.loadCountInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		counter.upDownInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		setOutputEnableLevel(counter, true)
	}

	private fun setControl(port: DigitalPort, value: Boolean) {
		port.setIncomingSignal(DigitalSignalFactory.of(value), signalHandler)
		calculate(counter, port)
	}

	private fun setData(value: ULong) {
		for (i in 0 until counter.branchCount.count) {
			val port = counter.getDataInput(i)
			port.setIncomingSignal(DigitalSignalFactory.of(port.bitWidth, value.shr(i * port.bitWidth.width).and(port.bitWidth.maxValue)), signalHandler)
			calculate(counter, port)
		}
	}

	private fun clockTick() {
		counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		calculate(counter, counter.clockInput)
		counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		calculate(counter, counter.clockInput)
	}
}
