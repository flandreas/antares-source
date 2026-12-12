package io.antarescircuit.antares.standardlibrary

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.net.PullDirection
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.antares.view.net.PullResistorView
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A bus transceiver between a tri-state driver on side A and a pull-down on side B. The transceiver sends A's 1 to B, then
 * turns off, so B falls back to 0, while A changes to 2 and then to 3. B's change makes the transceiver's disabled inner
 * B-to-A buffer recalculate 20 ns later, which sends the inner A net's value to the in/out A again. Arriving together with
 * A's 3, that value must not go back out as a change from inside and override the 3.
 */
class TransceiverEchoTest : AbstractStandardLibraryBasedCircuitTest() {

	private lateinit var transceiver: SubGraphVerticeView<*>
	private lateinit var driverA: TriStateBufferGate
	private lateinit var netA: Net<DigitalSignal>

	override fun createCircuit(): GraphView {
		val builder = TestCircuitBuilder("Transceiver echo", styleProvider, eventBus)
		transceiver = builder.add(LibraryModule.libraryHolder.getContainerLibraryElement(UUID("74c772de-7336-48a7-814a-7d5bc7d1829b"))!!
			.getNewInstance()) as SubGraphVerticeView<*>
		val a = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
		driverA = a.model
		netA = builder.connect(a, driverA.getOutput(), transceiver, transceiver.model.getInput("A")).model
		val pullDown = builder.addVerticeView(PullResistorView(PullDirection.LOW))
		pullDown.model.bitWidth = BW_4
		builder.connect(pullDown, pullDown.model.getOutput(), transceiver, transceiver.model.getInput("B"))
		return builder.build()
	}

	override fun setup() {
		super.setup()
		scheduler.isDeepExecution = true
		startSimulation(1000L)
	}

	@AfterTest
	fun stopCircuit() {
		stopSimulation()
	}

	@Test
	fun shouldKeepSideAsLatestValue() {
		val wrong = (30L..90L).mapNotNull { at ->
			val value = run(at)
			stopSimulation()
			startSimulation(1000L)
			if (value == "3") null else "A's last change at +$at ns: A = $value"
		}
		assertEquals(emptyList(), wrong)
	}

	/** Runs the sequence with A's change to 3 at [at] ns after the transceiver turns off; returns A's value at the end. */
	private fun run(at: Long): String {
		writeTransceiver("DIR", 1UL)
		writeTransceiver("!(EN)", 0UL)
		drive(1UL)
		val t0 = scheduler.executionTime + 1_000L
		proceedToNanos(t0)
		writeTransceiver("!(EN)", 1UL)
		proceedToNanos(t0 + 10)
		drive(2UL)
		proceedToNanos(t0 + at)
		drive(3UL)
		proceedToNanos(t0 + 1_000)
		return netA.signal?.let { if (it.isPartiallyUndefined || it.isFullyUndefined) it.toString() else it.getValue().toString(16) } ?: "-"
	}

	private fun drive(value: ULong) {
		write(driverA.getInputPort(), BW_4, value)
		write(driverA.getEnablePort(), BW_1, 1UL)
	}

	private fun writeTransceiver(port: String, value: ULong) =
		write(transceiver.model.getInput<DigitalSignal>(port) as DigitalPort, BW_1, value)

	private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
		port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
	}
}
