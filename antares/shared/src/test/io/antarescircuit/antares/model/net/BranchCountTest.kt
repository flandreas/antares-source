package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.signal.BitWidth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class BranchCountTest {

	@Test
	fun shouldYieldForBitWidth() {
		assertEquals(listOf(BranchCount.BC_2, BranchCount.BC_4, BranchCount.BC_8), BranchCount.forBitWidth(BitWidth.BW_8))
	}

	@Test
	fun shouldIncludeSingleBranchOnlyWhenRequested() {
		assertEquals(BranchCount.BC_1, BranchCount.withCount(1))
		for (bitWidth in BitWidth.PREDEFINED) {
			val splittingCounts = BranchCount.forBitWidth(bitWidth)
			assertFalse(BranchCount.BC_1 in splittingCounts)
			assertFalse(BranchCount.isSplittingSupported(bitWidth, BranchCount.BC_1))
			assertEquals(listOf(BranchCount.BC_1) + splittingCounts, BranchCount.forBitWidth(bitWidth, includeSingleBranch = true))
		}
	}
}
