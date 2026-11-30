package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.signal.BitWidth

/** Defines the number of equal-width data branches. Splitters and concentrators require at least two. */
data class BranchCount(val count: Int) {

	companion object {

		val PREDEFINED: List<BranchCount> = let {
			val result = mutableListOf<BranchCount>()
			for (i in 1 .. BitWidth.MAX) {
				result.add(BranchCount(i))
			}
			result
		}

		val BC_1: BranchCount get() = withCount(1)

		// Backward compatibility: Some old code (especially unit tests) use the former, restricted set
		val BC_2: BranchCount get() = withCount(2)
		val BC_4: BranchCount get() = withCount(4)
		val BC_8: BranchCount get() = withCount(8)

		/** Returns equal-width branch counts, excluding a single branch unless explicitly requested. */
		fun forBitWidth(bitWidth: BitWidth, includeSingleBranch: Boolean = false): List<BranchCount> =
			PREDEFINED.filter {
				(includeSingleBranch || it.count >= 2) && it.count <= bitWidth.width && bitWidth.width.mod(it.count) == 0
			}

		fun withCount(count: Int): BranchCount =
			PREDEFINED.firstOrNull { it.count == count } ?:
				throw IllegalArgumentException("Unknown BranchCount $count")

		fun isSplittingSupported(bitWidth: BitWidth, branchCount: BranchCount): Boolean {
			if (branchCount.count < BC_2.count || branchCount.count > bitWidth.width) {
				return false
			}
			if (!forBitWidth(bitWidth).contains(branchCount)) {
				return false
			}
			return true
		}
	}

	override fun toString(): String = count.toString()
}
