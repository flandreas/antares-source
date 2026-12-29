package io.antarescircuit.jabbah.graph.model.port

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.OutputPort
import io.antarescircuit.jabbah.graph.model.TestVertice
import io.antarescircuit.jabbah.graph.model.net.NetImpl
import kotlin.test.Test
import kotlin.test.assertEquals

class PortImplTest {

    private class RecordingNet : NetImpl<Boolean>() {
        val signals = mutableListOf<Boolean?>()

        override fun setSignal(
            signal: Boolean?,
            origin: OutputPort<Boolean>,
            immediatePort: OutputPort<Boolean>,
            signalHandler: SignalHandler,
            force: Boolean,
        ) {
            signals.add(signal)
        }
    }

    @Test
    fun shouldForwardInitialAndActualReleasesButSkipRepeatedReleases() {
        val handler = mock<SignalHandler>(MockMode.autofill)
        val port = PortImpl.createOutput<Boolean>(canBeUndefined = true)
        val net = RecordingNet()
        port.connectTo(net)

        port.setOutgoingSignal(null, handler)
        port.setOutgoingSignal(null, handler)
        port.setOutgoingSignalBuffered(true, handler)
        port.flush(handler, force = false)
        port.setOutgoingSignalBuffered(null, handler)
        port.flush(handler, force = false)
        port.flush(handler, force = false)

        assertEquals(listOf(null, true, null), net.signals)
    }

    @Test
    fun shouldResendUndefinedWhenForcedOrAfterRebuildingTheNet() {
        val handler = mock<SignalHandler>(MockMode.autofill)
        val port = PortImpl.createOutput<Boolean>(canBeUndefined = true)
        val net = RecordingNet()
        port.connectTo(net)

        port.setOutgoingSignal(null, handler)
        port.flush(handler, force = true)
        port.formNet(handler)
        port.flush(handler, force = false)

        assertEquals(3, net.signals.size)
    }

    @Test
    fun shouldKeepForwardingRepeatedReleasesFromBidirectionalPorts() {
        val handler = mock<SignalHandler>(MockMode.autofill)
        val port = PortImpl.createInOut<Boolean>()
        val net = RecordingNet()
        port.connectTo(net)

        port.setOutgoingSignal(null, handler)
        port.setOutgoingSignal(null, handler)

        assertEquals(2, net.signals.size)
    }

	/** Regression test for GitHub issue #685. */
	@Test
	fun shouldClearPortNameFromUI() {
		val vertice = TestVertice()
		vertice.getPort<Boolean>(1).name = "A"
		vertice.getPort<Boolean>(2).name = "B"

		// Property editor produces empty strings rather than null when clearing a field
		vertice.getPort<Boolean>(1).name = ""
		vertice.getPort<Boolean>(2).name = ""
	}
}
