package io.antarescircuit.antares

import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.net.PullDirection
import io.antarescircuit.antares.model.net.Tunnel
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.antares.view.net.PullResistorView
import io.antarescircuit.antares.view.net.tunnel.TunnelView
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.library.LibraryElement
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVertice
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A driver shares a pulled-down bus with two subcircuit in/outs whose inner drivers sit behind a [Tunnel],
 * directly or one subcircuit level deeper ([nested]).
 * The bus works like one net, even though the outer driver forms its nets before the subcircuits.
 */
abstract class AbstractSubCircuitInOutTunnelTest(private val nested: Boolean) : AbstractJvmCircuitTest() {

	private lateinit var circuitView: GraphView
	private val library get() = LibraryModule.libraryHolder.library

	private lateinit var subGraphVV: SubGraphVerticeView<out SubGraphVertice>
	private lateinit var otherSubGraphVV: SubGraphVerticeView<out SubGraphVertice>
	private lateinit var driver: TriStateBufferGate
	private lateinit var bus: Net<DigitalSignal>

	override fun getCircuitView(): GraphView = circuitView

	@BeforeTest
	override fun setup() {
		super.setup()
		setupLibrary()
		TestLibraryBuilder().addGraphView(buildTunnelDriver(), library)
		if (nested) {
			TestLibraryBuilder().addGraphView(buildNestedTunnelDriver(), library)
		}
		subGraphVV = newSubGraph()
		otherSubGraphVV = newSubGraph()

		val builder = TestCircuitBuilder("test", styleProvider, eventBus)
		val driverView = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
		driver = driverView.model
		builder.addVerticeView(subGraphVV)
		val edge = builder.connect(driverView, driver.getOutput(), subGraphVV, subGraphVV.model.getInput("IO"))
		val pullDown = builder.addVerticeView(PullResistorView(PullDirection.LOW))
		pullDown.model.bitWidth = BW_4
		builder.split(edge, 0, Point2D.ZERO, pullDown)
		builder.addVerticeView(otherSubGraphVV)
		builder.split(edge, 0, Point2D.ZERO, otherSubGraphVV.getPortView(otherSubGraphVV.model.getInput<DigitalSignal>("IO")))
		bus = edge.model
		circuitView = builder.build()

		scheduler.isDeepExecution = true
		startSimulation()
		write(driver.getEnablePort(), BW_1, 0UL)
		write(subGraphInput("EN"), BW_1, 0UL)
		write(subGraphInput("EN", otherSubGraphVV), BW_1, 0UL)
		proceedUntilQueueIsEmpty()
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun shouldTakeOuterValueAfterInnerDriverReleased() {
		write(subGraphInput("D"), BW_4, 5UL)
		write(subGraphInput("EN"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(5UL), bus.signal)

		write(subGraphInput("EN"), BW_1, 0UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(0UL), bus.signal)

		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)
		assertNull(bus.executionError)
	}

	@Test
	fun shouldDetectConflictWithInnerDriver() {
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)

		write(subGraphInput("D"), BW_4, 5UL)
		write(subGraphInput("EN"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertTrue(bus.executionError != null || subGraphNetError())
	}

	@Test
	fun shouldHandOverFromInnerToOuterDriverInOneStep() {
		write(subGraphInput("D"), BW_4, 5UL)
		write(subGraphInput("EN"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(5UL), bus.signal)

		write(subGraphInput("EN"), BW_1, 0UL)
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)
		assertNoError()
	}

	@Test
	fun shouldHandOverFromOuterToInnerDriverInOneStep() {
		write(driver.getInputPort(), BW_4, 3UL)
		write(driver.getEnablePort(), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(3UL), bus.signal)

		write(driver.getEnablePort(), BW_1, 0UL)
		write(subGraphInput("D"), BW_4, 5UL)
		write(subGraphInput("EN"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(5UL), bus.signal)
		assertNoError()
	}

	@Test
	fun shouldHandOverBetweenSubcircuitsInOneStep() {
		write(subGraphInput("D"), BW_4, 5UL)
		write(subGraphInput("EN"), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(5UL), bus.signal)

		write(subGraphInput("EN"), BW_1, 0UL)
		write(subGraphInput("D", otherSubGraphVV), BW_4, 6UL)
		write(subGraphInput("EN", otherSubGraphVV), BW_1, 1UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(6UL), bus.signal)
		assertNoError()

		write(subGraphInput("EN", otherSubGraphVV), BW_1, 0UL)
		proceedUntilQueueIsEmpty()
		assertEquals(signal(0UL), bus.signal)
		assertNoError()
	}

	private fun assertNoError() {
		assertNull(bus.executionError)
		assertTrue(!subGraphNetError(), "error in a subcircuit net")
	}

	private fun newSubGraph() = (library.get(if (nested) NESTED_TUNNEL_DRIVER else TUNNEL_DRIVER) as LibraryElement)
		.getNewInstance<SubGraphVerticeRef>() as SubGraphVerticeView<out SubGraphVertice>

	private fun subGraphNetError(): Boolean =
		listOf(subGraphVV, otherSubGraphVV).any { netError(it.model.getGraph()) }

	private fun netError(graph: Graph): Boolean =
		graph.elements.filterIsInstance<Net<*>>().any { it.executionError != null } ||
			graph.elements.filterIsInstance<SubGraphVerticeRef>().any { netError(it.getGraph()) }

	private fun subGraphInput(name: String, sub: SubGraphVerticeView<out SubGraphVertice> = subGraphVV) =
		sub.model.getInput<DigitalSignal>(name) as DigitalPort

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}

	private fun signal(value: ULong) = DigitalSignalFactory.of(BW_4, value)

	/** A subcircuit whose in/out IO reaches a tri-state, driven by inputs D and EN, through a tunnel. */
	private fun buildTunnelDriver(): GraphView {
		val builder = TestCircuitBuilder(TUNNEL_DRIVER, styleProvider, eventBus)
		val io = builder.addInOut("IO", BW_4)
		val ioTunnel = builder.addVerticeView(TunnelView(styleProvider, Tunnel("T").apply { bitWidth = BW_4 }))
		builder.connect(io, io.model.getOutput(), ioTunnel, ioTunnel.model.visiblePort)
		val triState = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
		val triStateTunnel = builder.addVerticeView(TunnelView(styleProvider, Tunnel("T").apply { bitWidth = BW_4 }))
		builder.connect(triState, triState.model.getOutput(), triStateTunnel, triStateTunnel.model.visiblePort)
		builder.connect(builder.addInput("D", BW_4), to = triState, toPort = triState.model.getInputPort())
		builder.connect(builder.addInput("EN", BW_1), to = triState, toPort = triState.model.getEnablePort())
		return builder.build()
	}

	/** A subcircuit whose in/out IO reaches a [buildTunnelDriver] through a tunnel. */
	private fun buildNestedTunnelDriver(): GraphView {
		val builder = TestCircuitBuilder(NESTED_TUNNEL_DRIVER, styleProvider, eventBus)
		val io = builder.addInOut("IO", BW_4)
		val ioTunnel = builder.addVerticeView(TunnelView(styleProvider, Tunnel("N").apply { bitWidth = BW_4 }))
		builder.connect(io, io.model.getOutput(), ioTunnel, ioTunnel.model.visiblePort)
		val inner = (library.get(TUNNEL_DRIVER) as LibraryElement).getNewInstance<SubGraphVerticeRef>() as SubGraphVerticeView<*>
		builder.addVerticeView(inner)
		val innerTunnel = builder.addVerticeView(TunnelView(styleProvider, Tunnel("N").apply { bitWidth = BW_4 }))
		builder.connect(innerTunnel, innerTunnel.model.visiblePort, inner, inner.model.getInput("IO"))
		builder.connect(builder.addInput("D", BW_4), to = inner, toPort = inner.model.getInput("D"))
		builder.connect(builder.addInput("EN", BW_1), to = inner, toPort = inner.model.getInput("EN"))
		return builder.build()
	}

	companion object {
		private const val TUNNEL_DRIVER = "TunnelDriver"
		private const val NESTED_TUNNEL_DRIVER = "NestedTunnelDriver"
	}
}

class SubCircuitInOutTunnelTest : AbstractSubCircuitInOutTunnelTest(nested = false)

class NestedSubCircuitInOutTunnelTest : AbstractSubCircuitInOutTunnelTest(nested = true)
