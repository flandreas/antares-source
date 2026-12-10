package io.antarescircuit.antares

import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.input.RealSwitch
import io.antarescircuit.antares.model.net.BidirectionalSplitter
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.net.PullDirection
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
import io.antarescircuit.antares.view.net.PullResistorView
import io.antarescircuit.antares.view.net.tunnel.TunnelView
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.library.LibraryElement
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Bidirectional connections whose sides take turns driving, so that one side drives a value again that it
 * drove before the other side's value passed through. The connection must pass it again, although the port
 * that forwarded the other side's value may still remember the old value as its input.
 */
abstract class AbstractBidirectionalRepeatedValueTest(private val pulled: Boolean) : AbstractJvmCircuitTest() {

	private lateinit var circuitView: GraphView
	private lateinit var builder: TestCircuitBuilder
	private val library get() = LibraryModule.libraryHolder.library

	private lateinit var tunnel: Side
	private lateinit var splitter: Side
	private lateinit var realSwitch: Side
	private lateinit var realSwitchModel: RealSwitch
	private lateinit var inOut: Side

	/** The drivers and nets of both sides of a connection, side B possibly split into several. */
	private class Side(
		val driverA: TriStateBufferGate, val netA: Net<DigitalSignal>, val bitWidthA: BitWidth,
		val driversB: List<TriStateBufferGate>, val netsB: List<Net<DigitalSignal>>, val bitWidthB: BitWidth,
	)

	override fun getCircuitView(): GraphView = circuitView

	@BeforeTest
	override fun setup() {
		super.setup()
		setupLibrary()
		TestLibraryBuilder().addInOutToInOut(library)
		builder = TestCircuitBuilder("test", styleProvider, eventBus)

		val tunnelA = builder.addVerticeView(TunnelView(styleProvider, Tunnel("T").apply { bitWidth = BW_4 }))
		val tunnelB = builder.addVerticeView(TunnelView(styleProvider, Tunnel("T").apply { bitWidth = BW_4 }))
		tunnel = side(tunnelA, tunnelA.model.visiblePort, BW_4, listOf(tunnelB to tunnelB.model.visiblePort), BW_4)

		val splitterView = builder.addVerticeView(BidirectionalSplitterView(model = BidirectionalSplitter(BW_4, BranchCount.BC_2)))
		splitter = side(splitterView, splitterView.model.getInput(1), BW_4,
			(2..3).map { splitterView to splitterView.model.getInput(it) }, BW_2)

		val switchView = builder.addVerticeView(RealSwitchView(model = RealSwitch(BW_4)))
		realSwitchModel = switchView.model
		realSwitch = side(switchView, switchView.model.getInput(1), BW_4, listOf(switchView to switchView.model.getInput(2)), BW_4)

		val inOutView = (library.get(TestLibraryBuilder.INOUT_TO_INOUT) as LibraryElement).getNewInstance<SubGraphVerticeRef>()
			as SubGraphVerticeView<*>
		builder.addVerticeView(inOutView)
		inOut = side(inOutView, inOutView.model.getInput("IO1"), BW_1, listOf(inOutView to inOutView.model.getInput("IO2")), BW_1)

		circuitView = builder.build()
		scheduler.isDeepExecution = true
		startSimulation()
		realSwitchModel.on(scheduler)
		for (s in listOf(tunnel, splitter, realSwitch, inOut)) {
			(listOf(s.driverA) + s.driversB).forEach { write(it.getEnablePort(), BW_1, 0UL) }
		}
		proceedUntilQueueIsEmpty()
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun tunnelShouldPassRepeatedValue() = assertRepeatedValuePasses(tunnel, 0b0110UL, 0b1001UL)

	@Test
	fun splitterShouldPassRepeatedValue() = assertRepeatedValuePasses(splitter, 0b0110UL, 0b1001UL)

	@Test
	fun realSwitchShouldPassRepeatedValue() = assertRepeatedValuePasses(realSwitch, 0b0110UL, 0b1001UL)

	@Test
	fun inOutShouldPassRepeatedValue() = assertRepeatedValuePasses(inOut, 1UL, 0UL)

	/** Side B drives [x], then side A drives [y], then side B drives [x] again; each time with the other side released. */
	private fun assertRepeatedValuePasses(side: Side, x: ULong, y: ULong) {
		driveB(side, x)
		proceedUntilQueueIsEmpty()
		assertNet(side.netA, side.bitWidthA, x, "B drives")

		side.driversB.forEach { release(it) }
		proceedUntilQueueIsEmpty()
		drive(side.driverA, side.bitWidthA, y)
		proceedUntilQueueIsEmpty()
		side.netsB.forEachIndexed { i, net -> assertNet(net, side.bitWidthB, part(side, y, i), "A drives") }

		release(side.driverA)
		proceedUntilQueueIsEmpty()
		driveB(side, x)
		proceedUntilQueueIsEmpty()
		assertNet(side.netA, side.bitWidthA, x, "B drives again")
	}

	private fun side(
		a: VerticeView<*>, portA: InputPort<DigitalSignal>, bitWidthA: BitWidth,
		b: List<Pair<VerticeView<*>, InputPort<DigitalSignal>>>, bitWidthB: BitWidth,
	): Side {
		val (driverA, netA) = connectDriver(a, portA, bitWidthA)
		val driversB = b.map { (v, port) -> connectDriver(v, port, bitWidthB) }
		return Side(driverA, netA, bitWidthA, driversB.map { it.first }, driversB.map { it.second }, bitWidthB)
	}

	private fun connectDriver(to: VerticeView<*>, port: InputPort<DigitalSignal>, bitWidth: BitWidth): Pair<TriStateBufferGate, Net<DigitalSignal>> {
		val driver = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(bitWidth)))
		val edge: EdgeView<DigitalSignal> = builder.connect(driver, driver.model.getOutput(), to, port)
		if (pulled) {
			val pullDown = builder.addVerticeView(PullResistorView(PullDirection.LOW))
			pullDown.model.bitWidth = bitWidth
			builder.split(edge, 0, Point2D.ZERO, pullDown)
		}
		return driver.model to edge.model
	}

	private fun part(side: Side, value: ULong, index: Int): ULong =
		if (side.driversB.size == 1) value else (value shr (index * side.bitWidthB.width)) and side.bitWidthB.maxValue

	private fun driveB(side: Side, value: ULong) =
		side.driversB.forEachIndexed { i, driver -> drive(driver, side.bitWidthB, part(side, value, i)) }

	private fun assertNet(net: Net<DigitalSignal>, bitWidth: BitWidth, value: ULong, step: String) {
		assertEquals(DigitalSignalFactory.of(bitWidth, value), net.signal, step)
		assertNull(net.executionError, step)
	}

	private fun drive(driver: TriStateBufferGate, bitWidth: BitWidth, value: ULong) {
		write(driver.getInputPort(), bitWidth, value)
		write(driver.getEnablePort(), BW_1, 1UL)
	}

	private fun release(driver: TriStateBufferGate) = write(driver.getEnablePort(), BW_1, 0UL)

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}
}

class BidirectionalRepeatedValueTest : AbstractBidirectionalRepeatedValueTest(pulled = false)

class PulledBidirectionalRepeatedValueTest : AbstractBidirectionalRepeatedValueTest(pulled = true)
