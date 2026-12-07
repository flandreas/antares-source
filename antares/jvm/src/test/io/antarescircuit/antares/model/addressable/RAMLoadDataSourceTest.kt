package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.AntaresJvmTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode
import dev.mokkery.mock
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RAMLoadDataSourceTest {

	private val signalHandler: SignalHandler = mock(MockMode.autofill)
	private val file: File = File.createTempFile("RAMLoadDataSourceTest", ".txt")
	private val ram: RAM

	init {
		AntaresJvmTestRule.configure()
		ram = RAM()
		file.writeText("11 22 33")
		ram.addressWidth = BitWidth.BW_8
		ram.dataWidth = BitWidth.BW_8
		ram.dataSource = file.absolutePath
	}

	@AfterTest
	fun deleteFile() {
		file.delete()
	}

	@Test
	fun shouldLoadDataSourceAtSimulationStart() {
		ram.loadDataSource = true
		ram.write(5, 99UL)

		ram.executionInitializeNonVolatile(signalHandler, null)

		assertEquals(0x11UL, ram.read(0))
		assertEquals(0x33UL, ram.read(2))
		assertEquals(0UL, ram.read(5))
	}

	@Test
	fun shouldStayClearWithoutLoadDataSource() {
		ram.executionInitializeNonVolatile(signalHandler, null)

		assertEquals(0UL, ram.read(0))
	}

	@Test
	fun shouldReloadOnEveryStartAfterWrites() {
		ram.loadDataSource = true
		ram.executionInitializeNonVolatile(signalHandler, null)
		ram.write(0, 0x77UL)
		ram.executionStoppedNonVolatile(signalHandler, null)

		ram.executionInitializeNonVolatile(signalHandler, null)

		assertEquals(0x11UL, ram.read(0))
	}

	@Test
	fun shouldKeepFileTooWideForDataWidthOut() {
		file.writeText("1FF")
		ram.loadDataSource = true

		ram.executionInitializeNonVolatile(signalHandler, null)

		assertEquals(0UL, ram.read(0))
	}
}
