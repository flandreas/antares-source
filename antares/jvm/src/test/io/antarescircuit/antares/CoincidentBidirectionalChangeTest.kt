package io.antarescircuit.antares

import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.input.RealSwitch
import io.antarescircuit.antares.model.net.BidirectionalSplitter
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.net.Tunnel
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_2
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.antares.view.input.RealSwitchView
import io.antarescircuit.antares.view.net.BidirectionalSplitterView
import io.antarescircuit.antares.view.net.tunnel.TunnelView
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Bidirectional connections (a [Tunnel] pair and a [BidirectionalSplitter]) whose drivers hand over the bus
 * in one simulation step, so both sides of the connection change at the same time.
 */
class CoincidentBidirectionalChangeTest : AbstractJvmCircuitTest() {

	private lateinit var circuitView: GraphView

	private lateinit var tunnelDriverA: TriStateBufferGate
	private lateinit var tunnelDriverB: TriStateBufferGate
	private lateinit var tunnelNetA: Net<DigitalSignal>
	private lateinit var tunnelNetB: Net<DigitalSignal>

	private lateinit var switchDrivers: List<TriStateBufferGate>
	private lateinit var switchNets: List<Net<DigitalSignal>>

	private lateinit var wideDriver: TriStateBufferGate
	private lateinit var narrowDrivers: List<TriStateBufferGate>
	private lateinit var wideNet: Net<DigitalSignal>
	private lateinit var narrowNets: List<Net<DigitalSignal>>

	override fun getCircuitView(): GraphView = circuitView

	@BeforeTest
	override fun setup() {
		super.setup()
		val builder = TestCircuitBuilder("test", styleProvider, eventBus)

		val tunnelNets = listOf("A", "B").map {
			val driver = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
			val tunnel = builder.addVerticeView(TunnelView(styleProvider, Tunnel("T").apply { bitWidth = BW_4 }))
			driver.model to builder.connect(driver, driver.model.getOutput(), tunnel, tunnel.model.visiblePort).model
		}
		tunnelDriverA = tunnelNets[0].first
		tunnelNetA = tunnelNets[0].second
		tunnelDriverB = tunnelNets[1].first
		tunnelNetB = tunnelNets[1].second

		val splitter = builder.addVerticeView(BidirectionalSplitterView(model = BidirectionalSplitter(BW_4, BranchCount.BC_2)))
		val wide = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
		wideDriver = wide.model
		wideNet = builder.connect(wide, wide.model.getOutput(), splitter, splitter.model.getInput(1)).model
		val narrow = (2..3).map { portId ->
			val driver = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_2)))
			driver.model to builder.connect(driver, driver.model.getOutput(), splitter, splitter.model.getInput(portId)).model
		}
		narrowDrivers = narrow.map { it.first }
		narrowNets = narrow.map { it.second }

		val switch = builder.addVerticeView(RealSwitchView(model = RealSwitch(BW_4)))
		val switchSides = (1..2).map { portId ->
			val driver = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
			driver.model to builder.connect(driver, driver.model.getOutput(), switch, switch.model.getInput(portId)).model
		}
		switchDrivers = switchSides.map { it.first }
		switchNets = switchSides.map { it.second }

		circuitView = builder.build()
		startSimulation()
		switch.model.on(scheduler)
		for (driver in listOf(tunnelDriverA, tunnelDriverB, wideDriver) + narrowDrivers + switchDrivers) {
			write(driver.getEnablePort(), BW_1, 0UL)
		}
		proceedUntilQueueIsEmpty()
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun tunnelShouldHandOverInOneStep() {
		drive(tunnelDriverA, BW_4, 5UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 5UL), tunnelNetA, tunnelNetB)

		release(tunnelDriverA)
		drive(tunnelDriverB, BW_4, 3UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 3UL), tunnelNetA, tunnelNetB)

		release(tunnelDriverB)
		drive(tunnelDriverA, BW_4, 6UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 6UL), tunnelNetA, tunnelNetB)
	}

	@Test
	fun realSwitchShouldHandOverInOneStep() {
		drive(switchDrivers[0], BW_4, 5UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 5UL), *switchNets.toTypedArray())

		release(switchDrivers[0])
		drive(switchDrivers[1], BW_4, 3UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 3UL), *switchNets.toTypedArray())

		release(switchDrivers[1])
		drive(switchDrivers[0], BW_4, 6UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 6UL), *switchNets.toTypedArray())
	}

	@Test
	fun splitterShouldHandOverFromWideToNarrowSideInOneStep() {
		drive(wideDriver, BW_4, 0UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_2, 0UL), *narrowNets.toTypedArray())

		release(wideDriver)
		narrowDrivers.forEach { drive(it, BW_2, 3UL) }
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 15UL), wideNet)
	}

	@Test
	fun splitterShouldHandOverFromNarrowToWideSideInOneStep() {
		narrowDrivers.forEach { drive(it, BW_2, 3UL) }
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_4, 15UL), wideNet)

		narrowDrivers.forEach { release(it) }
		drive(wideDriver, BW_4, 5UL)
		proceedUntilQueueIsEmpty()
		assertNets(signal(BW_2, 1UL), *narrowNets.toTypedArray())
	}

	private fun assertNets(expected: DigitalSignal, vararg nets: Net<DigitalSignal>) {
		for (net in nets) {
			assertEquals(expected, net.signal, "net ${net.id}")
			assertNull(net.executionError, "net ${net.id}")
		}
	}

	private fun drive(driver: TriStateBufferGate, bitWidth: BitWidth, value: ULong) {
		write(driver.getInputPort(), bitWidth, value)
		write(driver.getEnablePort(), BW_1, 1UL)
	}

	private fun release(driver: TriStateBufferGate) = write(driver.getEnablePort(), BW_1, 0UL)

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}

	private fun signal(bitWidth: BitWidth, value: ULong) = DigitalSignalFactory.of(bitWidth, value)
}
