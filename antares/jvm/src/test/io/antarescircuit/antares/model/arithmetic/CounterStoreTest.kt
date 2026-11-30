package io.antarescircuit.antares.model.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.jabbah.io.ElectricXmlReader
import io.antarescircuit.jabbah.io.ElectricXmlWriter
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.io.StoreXmlWriter
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class CounterStoreTest {

	init {
		AntaresTestRule.configure()
	}

	@Test
	fun shouldRestoreCounterConfiguration() {
		val original = Counter(BitWidth.BW_8, BranchCount.BC_4).apply {
			maximumValue = 99UL
			masterSlave = true
			clockLogic = Logic.NEGATIVE
			loadCountLogic = Logic.NEGATIVE
			upDownLogic = Logic.NEGATIVE
			enableOutputLogic = Logic.NEGATIVE
			enableInputLogic = Logic.POSITIVE
		}
		val restored = read(write(original))
		assertEquals(original.bitWidth, restored.bitWidth)
		assertEquals(original.branchCount, restored.branchCount)
		assertEquals(original.maximumValue, restored.maximumValue)
		assertEquals(original.masterSlave, restored.masterSlave)
		assertEquals(original.clockLogic, restored.clockLogic)
		assertEquals(original.loadCountLogic, restored.loadCountLogic)
		assertEquals(original.upDownLogic, restored.upDownLogic)
		assertEquals(original.enableOutputLogic, restored.enableOutputLogic)
		assertEquals(original.enableInputLogic, restored.enableInputLogic)
	}

	@Test
	fun shouldReadLegacyCounterWithoutNewProperties() {
		val xml = write(Counter(BitWidth.BW_8, BranchCount.BC_4))
			.replace(Regex(" (maximumValue|masterSlave|clockLogic|loadCountLogic|upDownLogic|enableOutputLogic|enableInputLogic)='[^']*'"), "")
		val restored = read(xml)
		assertEquals(BitWidth.BW_8, restored.bitWidth)
		assertEquals(BranchCount.BC_4, restored.branchCount)
		assertEquals(255UL, restored.maximumValue)
		assertEquals(false, restored.masterSlave)
		assertEquals(Logic.POSITIVE, restored.clockLogic)
		assertEquals(Logic.POSITIVE, restored.loadCountLogic)
		assertEquals(Logic.NEGATIVE, restored.upDownLogic)
		assertEquals(Logic.NEGATIVE, restored.enableOutputLogic)
		assertEquals(Logic.NEGATIVE, restored.enableInputLogic)
	}

	@Test
	fun shouldRestorePositiveLogicOverrides() {
		val original = Counter().apply {
			enableOutputLogic = Logic.POSITIVE
			upDownLogic = Logic.POSITIVE
			loadCountLogic = Logic.POSITIVE
		}
		val restored = read(write(original))
		assertEquals(Logic.POSITIVE, restored.enableOutputLogic)
		assertEquals(Logic.POSITIVE, restored.upDownLogic)
		assertEquals(Logic.POSITIVE, restored.loadCountLogic)
	}

	@Test
	fun shouldRestoreSingleFullWidthBranch() {
		for (bitWidth in listOf(BitWidth.BW_1, BitWidth.BW_8, BitWidth.of(64))) {
			val restored = read(write(Counter(bitWidth, BranchCount.BC_1)))
			assertEquals(bitWidth, restored.bitWidth)
			assertEquals(BranchCount.BC_1, restored.branchCount)
			assertEquals(9, restored.portsCount)
			assertEquals(bitWidth, restored.getDataInput(0).bitWidth)
			assertEquals(bitWidth, restored.getDataOutput(0).bitWidth)
			assertEquals(bitWidth.maxValue, restored.maximumValue)
		}
	}

	@Test
	fun shouldRestoreFull64BitMaximum() {
		val restored = read(write(Counter(BitWidth.of(64), BranchCount.BC_2)))
		assertEquals(ULong.MAX_VALUE, restored.maximumValue)
	}

	private fun write(counter: Counter): String {
		val output = ByteArrayOutputStream()
		StoreXmlWriter(ElectricXmlWriter(output)).writeStorable(counter)
		return output.toString(Charsets.UTF_8)
	}

	private fun read(xml: String): Counter =
		StoreXmlReader(ElectricXmlReader(xml.byteInputStream())).readStorable()
}
