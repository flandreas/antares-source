package io.antarescircuit.antares.view.gate

import io.antarescircuit.antares.AbstractCircuitTest
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.GraphViewBuilder
import kotlin.test.*

class TriStateBufferGateViewIntegrationTest : AbstractCircuitTest() {

	private lateinit var builder: GraphViewBuilder<DigitalSignal>
	private lateinit var triStateBGV1: TriStateBufferGateView
	private lateinit var triStateBGV2: TriStateBufferGateView
	private lateinit var net: Net<DigitalSignal>

	override fun getCircuitView(): GraphView = builder.graphView

	@BeforeTest
	override fun setup() {
		super.setup()
		builder = GraphViewBuilder("test")
		triStateBGV1 = builder.addVerticeView(TriStateBufferGateView())
		triStateBGV2 = builder.addVerticeView(TriStateBufferGateView())
		net = builder.connect(triStateBGV1, triStateBGV2, triStateBGV2.model.getOutputPort()).model
	}

	@Test
	fun shouldBeUndefinedOnSimulationStart() {
		startSimulation(1000L)

		assertEquals(DigitalSignalFactory.of(Bit.Undefined), net.signal)
		assertFalse(net.isError)
	}

	@Test
	fun shouldAssertOutputOfSingleGate() {
		startSimulation(1000L)
		triStateBGV1.model.getInputPort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		triStateBGV1.model.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		proceedToNanos(2000)

		assertEquals(DigitalSignalFactory.of(Bit.True), net.signal)
		assertFalse(net.isError)
	}

	@Test
	fun shouldAssertEqualOutputs() {
		startSimulation(1000L)
		triStateBGV1.model.getInputPort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		triStateBGV1.model.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		proceedToNanos(2000)

		triStateBGV2.model.getInputPort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		triStateBGV2.model.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		proceedToNanos(3000)

		assertEquals(DigitalSignalFactory.of(Bit.True), net.signal)
		assertFalse(net.isError)
	}

	@Test
	fun shouldDetectDifferingOutputsAsError() {
		startSimulation(1000L)

		produceError()

		assertTrue(net.isError)
	}

	private fun produceError() {
		triStateBGV1.model.getInputPort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		triStateBGV1.model.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		proceedToNanos(2000)
		triStateBGV2.model.getInputPort().setIncomingSignal(DigitalSignalFactory.of(Bit.False), scheduler)
		triStateBGV2.model.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), scheduler)
		proceedToNanos(3000)
	}

	@Test
	fun shouldRecoverFromErrorByUndefinedOutput() {
		startSimulation(1000L)

		produceError()
		assertTrue(net.isError)

		//triStateBGV2.model.getInputPort().setIncomingSignal(DigitalSignalFactory.of(Bit.False), scheduler)
		triStateBGV2.model.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.False), scheduler)
		proceedUntilQueueIsEmpty()

		assertEquals(DigitalSignalFactory.of(Bit.True), net.signal)
		assertFalse(net.isError)
	}
}