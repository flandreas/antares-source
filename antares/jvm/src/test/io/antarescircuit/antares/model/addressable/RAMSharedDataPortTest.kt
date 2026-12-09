package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.standardlibrary.AbstractStandardLibraryBasedCircuitTest
import io.antarescircuit.antares.view.addressable.RAMView
import io.antarescircuit.antares.view.addressable.ROMView
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * RAMs whose shared D port sits on one bus with a ROM and a tri-state driver, as in a CPU's store path.
 * A memory that switches to write or is deselected must release the bus, so the driver's value reaches it.
 */
class RAMSharedDataPortTest : AbstractStandardLibraryBasedCircuitTest() {

	private lateinit var ram: RAM
	private lateinit var otherRam: RAM
	private lateinit var rom: ROM
	private lateinit var driver: TriStateBufferGate
	private lateinit var bus: Net<DigitalSignal>

	override fun createCircuit(): GraphView {
		val builder = TestCircuitBuilder("RAM with shared data port on a bus", styleProvider, eventBus)
		val ramView = builder.addVerticeView(RAMView())
		ram = ramView.model
		val otherRamView = builder.addVerticeView(RAMView())
		otherRam = otherRamView.model
		for (r in listOf(ram, otherRam)) {
			r.addressWidth = BW_4
			r.dataWidth = BW_4
		}
		val driverView = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
		driver = driverView.model
		val edge = builder.connect(driverView, driver.getOutput(), ramView, ram.getDataPort())
		builder.split(edge, 0, Point2D.ZERO, otherRamView.getPortView(otherRam.getDataPort()))
		val romView = builder.addVerticeView(ROMView())
		rom = romView.model
		rom.addressWidth = BW_4
		rom.dataWidth = BW_4
		builder.split(edge, 0, Point2D.ZERO, romView.getPortView(rom.getDataPort()))
		bus = edge.model
		return builder.build()
	}

	override fun setup() {
		super.setup()
		startSimulation(1000L)
		ram.write(1, 7UL)
		otherRam.write(1, 6UL)
		rom.write(1, 4UL)
		write(rom.getChipSelectInput(), BW_1, 0UL)
		write(rom.getAddressInput(), BW_4, 1UL)
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun shouldReleaseBusWhenSwitchingToWrite() {
		select(otherRam, false)
		select(ram, true)
		write(ram.getWriteInput(), BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(7UL), bus.signal)

		// The driver starts while the RAM still reads, then the RAM switches to write
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		write(ram.getWriteInput(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)
		assertNull(bus.executionError)

		write(ram.getClockInput()!!, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(3UL, ram.read(1))
	}

	@Test
	fun shouldTakeBusValueAtWriteAfterReadingIt() {
		select(otherRam, false)
		select(ram, true)
		write(ram.getWriteInput(), BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 1UL)
		proceedUntilQueueIsEmpty()

		// The RAM switches to write in the same step as the driver starts
		write(ram.getWriteInput(), BW_1, 1UL)
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)

		write(ram.getClockInput()!!, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(3UL, ram.read(1))
	}

	@Test
	fun shouldReleaseBusWhenDeselectedTogetherWithAnotherInput() {
		select(otherRam, false)
		select(ram, true)
		write(ram.getWriteInput(), BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(7UL), bus.signal)

		// Deselected together with an address change, so the act only sees the address as changed port; then selected again for writing
		write(ram.getChipSelectInput(), BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 2UL)
		proceedUntilQueueIsEmpty()
		assertTrue(ram.getDataPort().getOutgoingSignal()!!.isFullyUndefined)
		write(ram.getWriteInput(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		write(ram.getChipSelectInput(), BW_1, 1UL)
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)

		write(ram.getClockInput()!!, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(3UL, ram.read(2))
	}

	@Test
	fun shouldReleaseBusWhenDeselectedTogetherWithItsOwnDataChange() {
		select(otherRam, false)
		select(ram, true)
		write(ram.getWriteInput(), BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(7UL), bus.signal)

		// Deselected together with a change arriving at D, so the act sees D as changed port
		write(ram.getChipSelectInput(), BW_1, 0UL)
		write(ram.getDataPort(), BW_4, 5UL)
		proceedUntilQueueIsEmpty()
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)
		assertNull(bus.executionError)
	}

	@Test
	fun shouldHandOverBusFromROMToRAMInOneStep() {
		select(otherRam, false)
		select(ram, false)
		write(ram.getWriteInput(), BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 1UL)
		write(rom.getChipSelectInput(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(4UL), bus.signal)

		write(rom.getChipSelectInput(), BW_1, 0UL)
		write(ram.getChipSelectInput(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(7UL), bus.signal)
		assertNull(bus.executionError)

		write(ram.getChipSelectInput(), BW_1, 0UL)
		write(rom.getChipSelectInput(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(4UL), bus.signal)
		assertNull(bus.executionError)
	}

	@Test
	fun shouldHandOverBusFromROMToDriverInOneStep() {
		select(otherRam, false)
		select(ram, false)
		write(rom.getChipSelectInput(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(4UL), bus.signal)

		write(rom.getChipSelectInput(), BW_1, 0UL)
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)
		assertNull(bus.executionError)
	}

	@Test
	fun shouldWriteParallelRAMs() {
		for (r in listOf(ram, otherRam)) {
			select(r, true)
			write(r.getWriteInput(), BW_1, 1UL)
			write(r.getAddressInput(), BW_4, 2UL)
		}
		write(driver.getInputPort(), BW_4, 5UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		for (r in listOf(ram, otherRam)) {
			write(r.getClockInput()!!, BW_1, 1UL)
		}
		proceedUntilQueueIsEmpty()
		assertEquals(5UL, ram.read(2))
		assertEquals(5UL, otherRam.read(2))
	}

	private fun select(r: RAM, selected: Boolean) {
		write(r.getChipSelectInput(), BW_1, if (selected) 1UL else 0UL)
		write(r.getClockInput()!!, BW_1, 0UL)
	}

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}

	private fun signal(value: ULong) = DigitalSignalFactory.of(BW_4, value)
}
