package io.antarescircuit.antares.model.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.signal.BitWidth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CounterTest : AbstractCounterTest(){

	private val counter: Counter

	init {
		AntaresTestRule.configure()
		counter = Counter()
	}

	@Test
	fun shouldDefaultToCountingUpWithEnabledOutputs() {
		assertEquals(false, counter.masterSlave)
		assertEquals(Logic.NEGATIVE, counter.enableOutput.logic)
		assertEquals(Logic.NEGATIVE, counter.enableInput.logic)
		assertEquals("OE", counter.enableOutput.name)
		assertEquals("EN", counter.enableInput.name)
		assertEquals(Logic.NEGATIVE, counter.upDownInput.logic)
		assertEquals(Logic.POSITIVE, counter.loadCountInput.logic)
		assertEquals(Logic.POSITIVE, counter.clockInput.logic)
		assertEquals(Logic.POSITIVE, counter.resetInput.logic)
	}

	@Test
	fun shouldInitializeZero() {
		counter.executionInitialize(signalHandler)
		setOutputEnableLevel(counter, false)
		counter.executionStart(signalHandler)

		assertDataOutput(counter, 0UL)
	}

	@Test
	fun shouldAdjustMaximumWhenBitWidthChanges() {
		counter.bitWidth = BitWidth.BW_8
		assertEquals(255UL, counter.maximumValue)
		counter.maximumValue = 100UL
		counter.bitWidth = BitWidth.BW_4
		assertEquals(15UL, counter.maximumValue)
		counter.maximumValue = 9UL
		counter.bitWidth = BitWidth.BW_8
		assertEquals(9UL, counter.maximumValue)
	}

	@Test
	fun shouldUseOneFullWidthDataInputAndOutput() {
		for (bitWidth in listOf(BitWidth.BW_1, BitWidth.BW_8, BitWidth.of(64))) {
			val singleBranchCounter = Counter(bitWidth, BranchCount.BC_1)
			assertTrue(BranchCount.BC_1 in singleBranchCounter.supportedBranchCounts)
			assertEquals(9, singleBranchCounter.portsCount)
			assertEquals(bitWidth, singleBranchCounter.getDataInput(0).bitWidth)
			assertEquals(bitWidth, singleBranchCounter.getDataOutput(0).bitWidth)
		}
	}

	@Test
	fun shouldPreserveSingleBranchWhenBitWidthChanges() {
		counter.branchCount = BranchCount.BC_1
		for (bitWidth in listOf(BitWidth.BW_8, BitWidth.of(64), BitWidth.BW_1)) {
			counter.bitWidth = bitWidth
			assertEquals(BranchCount.BC_1, counter.branchCount)
			assertEquals(9, counter.portsCount)
			assertEquals(bitWidth, counter.getDataInput(0).bitWidth)
			assertEquals(bitWidth, counter.getDataOutput(0).bitWidth)
		}
	}

	@Test
	fun shouldPreserveSupportedBranchCountAndFallBackToSingleBranch() {
		counter.bitWidth = BitWidth.BW_8
		assertEquals(BranchCount.BC_4, counter.branchCount)
		counter.bitWidth = BitWidth.BW_3
		assertEquals(BranchCount.BC_1, counter.branchCount)
		assertEquals(BitWidth.BW_3, counter.dataElementBitWidth)
	}

	@Test
	fun shouldRejectBranchCountsThatDoNotDivideBitWidth() {
		assertFailsWith<IllegalArgumentException> { Counter(BitWidth.BW_3, BranchCount.BC_2) }
		counter.branchCount = BranchCount.BC_1
		counter.branchCount = BranchCount.withCount(3)
		assertEquals(BranchCount.BC_1, counter.branchCount)
		assertEquals(9, counter.portsCount)
	}

	@Test
	fun shouldRejectMaximumOutsideBitWidth() {
		assertFailsWith<IllegalArgumentException> { counter.maximumValue = 16UL }
		assertEquals(15UL, counter.maximumValue)
	}
}
