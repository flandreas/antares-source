package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.addressable.AsynchronousRAM
import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_8
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.standardlibrary.AbstractStandardLibraryBasedCircuitTest
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.antares.view.net.ConcentratorView
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConcentratorBusTest : AbstractStandardLibraryBasedCircuitTest() {

    private lateinit var ram: AsynchronousRAM
    private lateinit var driver: TriStateBufferGate
    private lateinit var combiner: Concentrator

    override fun createCircuit(): GraphView {
        val builder = TestCircuitBuilder("Low nibble and RAM on a shared bus", styleProvider, eventBus)
        val ramView = builder.addVerticeView(AsynchronousRAMView())
        ram = ramView.model
        ram.addressWidth = BW_4
        ram.dataWidth = BW_8
        val driverView = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
        driver = driverView.model
        val combinerView = builder.addVerticeView(ConcentratorView(model = Concentrator(BW_8, BranchCount.BC_2)))
        combiner = combinerView.model
        builder.connect(driverView, driver.getOutput(), combinerView, combiner.narrowSidePorts.first())
        builder.connect(combinerView, combiner.wideSidePort, ramView, ram.getDataPort())
        return builder.build()
    }

    @AfterTest
    fun stopCircuit() {
        stopSimulation()
    }

    @Test
    fun shouldRecoverRamByteWhenLowNibbleIsReleasedDuringRead() {
        startSimulation(1000L)
        val bus = combiner.wideSidePort.net!!
        val released = DigitalSignalFactory.undefined(BW_8)
        val nibble = DigitalSignalFactory.of(BW_4, 0xEUL)
        val byte = DigitalSignalFactory.of(BW_8, 0x1CUL)
        ram.write(14, 0x1CUL)
        drive(ram.getAddressInput(), 14UL)
        drive(ram.getChipEnableInput(), 0UL)
        drive(ram.getWriteEnableInput(), 1UL)
        drive(driver.getInputPort(), 14UL)

        for (ramFirst in listOf(false, true)) {
            drive(ram.getOutputEnableInput(), 1UL)
            drive(driver.getEnablePort(), 1UL)
            proceedUntilQueueIsEmpty()
            assertEquals(released.defineSubword(nibble, 0), bus.signal)

            // Both changes happen at the same simulation time, in either queue order.
            if (ramFirst) {
                drive(ram.getOutputEnableInput(), 0UL)
                drive(driver.getEnablePort(), 0UL)
            } else {
                drive(driver.getEnablePort(), 0UL)
                drive(ram.getOutputEnableInput(), 0UL)
            }
            proceedUntilQueueIsEmpty()
            assertEquals(byte, ram.getDataPort().getOutgoingSignal())
            assertEquals(released, combiner.wideSidePort.getOutgoingSignal())
            assertEquals(byte, bus.signal)
            assertNull(bus.executionError)

            drive(ram.getOutputEnableInput(), 1UL)
            proceedUntilQueueIsEmpty()
            assertEquals(released, bus.signal)
        }
    }

    private fun drive(port: DigitalPort, value: ULong) {
        port.setIncomingSignal(DigitalSignalFactory.of(port.bitWidth, value), scheduler)
    }
}
