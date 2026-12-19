package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class AbstractBranchCountSplitterTest {

	init {
		AntaresTestRule.configure()
	}

	@Test
	fun shouldKeepSingleBranchesUnsupportedForAllSplitterTypes() {
		val factories: List<(BitWidth, BranchCount) -> AbstractBranchCountSplitter> = listOf(
			{ width, count -> Splitter(width, count) },
			{ width, count -> Concentrator(width, count) },
			{ width, count -> BidirectionalSplitter(width, count) },
		)
		for (create in factories) {
			assertFailsWith<IllegalArgumentException> { create(BitWidth.BW_8, BranchCount.BC_1) }
			val splitter = create(BitWidth.BW_4, BranchCount.BC_4)
			assertFalse(BranchCount.BC_1 in splitter.supportedBranchCounts)
			splitter.branchCount = BranchCount.BC_1
			assertEquals(BranchCount.BC_4, splitter.branchCount)
			assertEquals(5, splitter.portsCount)
		}
	}

	@Test
	fun changingTheBitWidthKeepsTheBranchCountWhileItDividesTheWidth() {
		val factories: List<(BitWidth, BranchCount) -> AbstractBranchCountSplitter> = listOf(
			{ width, count -> Splitter(width, count) },
			{ width, count -> Concentrator(width, count) },
			{ width, count -> BidirectionalSplitter(width, count) },
		)
		for (create in factories) {
			val splitter = create(BitWidth.BW_8, BranchCount.BC_4)
			splitter.bitWidth = BitWidth.BW_4
			assertEquals(BranchCount.BC_4, splitter.branchCount)
			assertEquals(5, splitter.portsCount)
			splitter.bitWidth = BitWidth.BW_8
			assertEquals(BranchCount.BC_4, splitter.branchCount)
			assertEquals(BitWidth.of(2), splitter.narrowSideBitWidth)
			// 4 doesn't divide 6: back to the smallest split
			splitter.bitWidth = BitWidth.of(6)
			assertEquals(BranchCount.BC_2, splitter.branchCount)
			assertEquals(3, splitter.portsCount)
			assertEquals(BitWidth.of(3), splitter.narrowSideBitWidth)
		}
	}
}
