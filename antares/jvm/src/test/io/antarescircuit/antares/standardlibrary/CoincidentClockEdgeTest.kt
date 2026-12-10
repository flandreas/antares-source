package io.antarescircuit.antares.standardlibrary

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.addressable.RAM
import io.antarescircuit.antares.model.arithmetic.Counter
import io.antarescircuit.antares.model.input.Terminal
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_8
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_16
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.addressable.RAMView
import io.antarescircuit.antares.view.arithmetic.CounterView
import io.antarescircuit.antares.view.output.TerminalView
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Clocked parts whose clock edge arrives in the same simulation step as a change of another input.
 * The edge must take effect, whatever the order of the two changes.
 */
class CoincidentClockEdgeTest : AbstractStandardLibraryBasedCircuitTest() {

	private lateinit var flipFlop: SubGraphVerticeView<*>
	private lateinit var register: SubGraphVerticeView<*>
	private lateinit var counter: Counter
	private lateinit var terminal: Terminal
	private lateinit var ram: RAM

	override fun createCircuit(): GraphView {
		val builder = TestCircuitBuilder("Coincident clock edges", styleProvider, eventBus)
		flipFlop = builder.add(libraryElement(D_FLIP_FLOP).getNewInstance()) as SubGraphVerticeView<*>
		register = builder.add(libraryElement(BUS_REGISTER_16).getNewInstance()) as SubGraphVerticeView<*>
		counter = builder.addVerticeView(CounterView(styleProvider, Counter())).model
		terminal = builder.addVerticeView(TerminalView(styleProvider, Terminal())).model
		ram = builder.addVerticeView(RAMView()).model
		ram.addressWidth = BW_4
		ram.dataWidth = BW_4
		return builder.build()
	}

	override fun setup() {
		super.setup()
		scheduler.isDeepExecution = false
		startSimulation()

		write(input(flipFlop, "!(PRE)"), BW_1, 1UL)
		write(input(flipFlop, "!(CLR)"), BW_1, 1UL)
		write(input(flipFlop, "C"), BW_1, 0UL)
		write(input(flipFlop, "D"), BW_1, 0UL)

		write(input(register, "CLR"), BW_1, 0UL)
		write(input(register, "!(EN)"), BW_1, 0UL)
		write(input(register, "OE"), BW_1, 0UL)
		write(input(register, "C"), BW_1, 0UL)
		write(input(register, "D"), BW_16, 0x1234UL)

		// Enabled, output enabled, counting up, not reset
		for (port in listOf(counter.enableInput, counter.enableOutput, counter.upDownInput, counter.loadCountInput, counter.resetInput, counter.clockInput)) {
			write(port, BW_1, 0UL)
		}
		for (i in 0 until 4) {
			write(counter.getDataInput(i), BW_1, 0UL)
		}

		write(terminal.clearInput, BW_1, 0UL)
		write(terminal.writeEnableInput, BW_1, 1UL)
		write(terminal.dataInput, BW_8, 'A'.code.toULong())
		write(terminal.clockInput, BW_1, 0UL)

		write(ram.getChipSelectInput(), BW_1, 1UL)
		write(ram.getWriteInput(), BW_1, 1UL)
		write(ram.getAddressInput(), BW_4, 1UL)
		write(ram.getDataPort(), BW_4, 9UL)
		write(ram.getClockInput()!!, BW_1, 0UL)
		proceedUntilQueueIsEmpty()
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun flipFlopShouldSampleEdgeFollowedByDataChange() {
		write(input(flipFlop, "D"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()

		write(input(flipFlop, "C"), BW_1, 1UL)
		write(input(flipFlop, "D"), BW_1, 0UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(BW_1, 1UL), output(flipFlop, "Q"))
	}

	@Test
	fun flipFlopShouldSampleEdgePrecededByDataChange() {
		write(input(flipFlop, "D"), BW_1, 1UL)
		write(input(flipFlop, "C"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(BW_1, 1UL), output(flipFlop, "Q"))
	}

	@Test
	fun flipFlopShouldIgnoreZeroWidthClockPulse() {
		write(input(flipFlop, "D"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()

		write(input(flipFlop, "C"), BW_1, 1UL)
		write(input(flipFlop, "C"), BW_1, 0UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(BW_1, 0UL), output(flipFlop, "Q"))
	}

	@Test
	fun registerShouldLoadAtEdgeFollowedByOutputEnable() {
		write(input(register, "C"), BW_1, 1UL)
		write(input(register, "OE"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(BW_16, 0x1234UL), output(register, "O"))
	}

	@Test
	fun registerShouldLoadAtEdgeFollowedByDataChange() {
		write(input(register, "OE"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()

		write(input(register, "C"), BW_1, 1UL)
		write(input(register, "D"), BW_16, 0x5678UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(BW_16, 0x1234UL), output(register, "O"))
	}

	@Test
	fun registerShouldLoadAtEdgePrecededByDataChange() {
		write(input(register, "OE"), BW_1, 1UL)
		write(input(register, "D"), BW_16, 0x5678UL)
		write(input(register, "C"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(BW_16, 0x5678UL), output(register, "O"))
	}

	@Test
	fun counterShouldCountAtEdgePrecededByDataChange() {
		write(counter.getDataInput(0), BW_1, 1UL)
		write(counter.clockInput, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(1UL, counter.value)
	}

	@Test
	fun terminalShouldTakeCharacterAtEdgePrecededByDataChange() {
		write(terminal.dataInput, BW_8, 'B'.code.toULong())
		write(terminal.clockInput, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(listOf('B'), terminal.getRow(0).filter { it != ' ' })
	}

	@Test
	fun counterShouldCountAtEdgeFollowedByDataChange() {
		write(counter.clockInput, BW_1, 1UL)
		write(counter.getDataInput(0), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(1UL, counter.value)
	}

	@Test
	fun terminalShouldTakeCharacterAtEdgeFollowedByDataChange() {
		write(terminal.clockInput, BW_1, 1UL)
		write(terminal.dataInput, BW_8, 'B'.code.toULong())
		proceedUntilQueueIsEmpty()
		assertTrue(terminal.displayedRowsCount > 0 && terminal.getRow(0).isNotEmpty(), "no character taken")
	}

	@Test
	fun ramShouldWriteAtEdgeFollowedByAddressChange() {
		write(ram.getClockInput()!!, BW_1, 1UL)
		write(ram.getAddressInput(), BW_4, 2UL)
		proceedUntilQueueIsEmpty()
		assertTrue(ram.read(1) == 9UL || ram.read(2) == 9UL, "nothing written")
	}

	@Test
	fun ramShouldWriteAtEdgePrecededByAddressChange() {
		write(ram.getAddressInput(), BW_4, 2UL)
		write(ram.getClockInput()!!, BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(9UL, ram.read(2))
	}

	private fun libraryElement(uuid: String) = LibraryModule.libraryHolder.getContainerLibraryElement(UUID(uuid))!!

	private fun input(part: SubGraphVerticeView<*>, name: String) = part.model.getInput<DigitalSignal>(name) as DigitalPort

	private fun output(part: SubGraphVerticeView<*>, name: String) = part.model.getOutput<DigitalSignal>(name).getOutgoingSignal()

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}

	private fun signal(bitWidth: BitWidth, value: ULong) = DigitalSignalFactory.of(bitWidth, value)

	companion object {
		private const val D_FLIP_FLOP = "f5ffee61-6d3e-453e-a352-e702a06b11d2"
		private const val BUS_REGISTER_16 = "243dfe78-61a6-466d-b27b-2c29b5cae010"
	}
}
