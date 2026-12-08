package io.antarescircuit.antares.standardlibrary

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.addressable.RAM
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.addressable.RAMView
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Bus transceiver whose B side shares the data net of a RAM, as in a CPU's store path.
 * A value its inner driver puts on the bus must get out even if the inner net carried the same value earlier.
 */
class BusTransceiverInOutTest : AbstractStandardLibraryBasedCircuitTest() {

	private lateinit var transceiver: SubGraphVerticeView<*>
	private lateinit var ram: RAM
	private lateinit var bus: Net<DigitalSignal>

	override fun createCircuit(): GraphView {
		val builder = TestCircuitBuilder("Bus transceiver on RAM data", styleProvider, eventBus)
		transceiver = builder.add(LibraryModule.libraryHolder.getContainerLibraryElement(UUID("74c772de-7336-48a7-814a-7d5bc7d1829b"))!!
			.getNewInstance()) as SubGraphVerticeView<*>
		val ramView = builder.addVerticeView(RAMView())
		ram = ramView.model
		ram.addressWidth = BW_4
		ram.dataWidth = BW_4
		bus = builder.connect(ramView, ram.getDataPort(), transceiver, transceiver.model.getInput("B")).model
		return builder.build()
	}

	override fun setup() {
		super.setup()
		scheduler.isDeepExecution = true
		startSimulation(1000L)
		ram.write(1, 7UL)
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun shouldStoreValueTheBusCarriedBefore() {
		writeTransceiver("DIR", BW_1, 1UL)
		writeTransceiver("!(EN)", BW_1, 1UL)
		writeTransceiver("A", BW_4, 3UL)
		write(ram.getChipSelectInput(), BW_1, 1UL)
		write(ram.getWriteInput(), BW_1, 0UL)
		write(ram.getClockInput()!!, BW_1, 0UL)
		write(ram.getAddressInput(), BW_4, 0UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(0UL), bus.signal)

		// The disabled inner driver resends its undefined output while the RAM puts 0 on the bus
		writeTransceiver("A", BW_4, 0UL)
		proceedUntilQueueIsEmpty()

		write(ram.getAddressInput(), BW_4, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(7UL), bus.signal)

		// The RAM releases the bus for writing and the transceiver drives the 0 the bus carried before
		write(ram.getWriteInput(), BW_1, 1UL)
		writeTransceiver("!(EN)", BW_1, 0UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(0UL), bus.signal)

		write(ram.getClockInput()!!, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(0UL, ram.read(1))
	}

	private fun writeTransceiver(port: String, bitWidth: BitWidth, value: ULong) =
		write(transceiver.model.getInput<DigitalSignal>(port) as DigitalPort, bitWidth, value)

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}

	private fun signal(value: ULong) = DigitalSignalFactory.of(BW_4, value)
}
