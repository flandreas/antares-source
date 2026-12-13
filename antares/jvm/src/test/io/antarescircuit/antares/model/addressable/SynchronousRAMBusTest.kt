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
import io.antarescircuit.antares.view.addressable.SynchronousRAMView
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two [SynchronousRAM]s whose D sit on one bus with a tri-state driver. */
class SynchronousRAMBusTest : AbstractStandardLibraryBasedCircuitTest() {

    private lateinit var ram: SynchronousRAM
    private lateinit var otherRam: SynchronousRAM
    private lateinit var driver: TriStateBufferGate
    private lateinit var bus: Net<DigitalSignal>

    override fun createCircuit(): GraphView {
        val builder = TestCircuitBuilder("Synchronous RAMs on a bus", styleProvider, eventBus)
        val ramView = builder.addVerticeView(SynchronousRAMView())
        ram = ramView.model
        val otherRamView = builder.addVerticeView(SynchronousRAMView())
        otherRam = otherRamView.model
        for (r in listOf(ram, otherRam)) {
            r.addressWidth = BW_4
            r.dataWidth = BW_4
        }
        val driverView = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
        driver = driverView.model
        val edge = builder.connect(driverView, driver.getOutput(), ramView, ram.getDataPort())
        builder.split(edge, 0, Point2D.ZERO, otherRamView.getPortView(otherRam.getDataPort()))
        bus = edge.model
        return builder.build()
    }

    override fun setup() {
        super.setup()
        startSimulation(1000L)
        ram.write(1, 7UL)
        otherRam.write(1, 6UL)
        for (r in listOf(ram, otherRam)) {
            write(r.getChipSelectInput(), BW_1, 0UL)
            write(r.getWriteInput(), BW_1, 0UL)
            write(r.getClockInput(), BW_1, 0UL)
            write(r.getAddressInput(), BW_4, 1UL)
        }
        write(driver.getEnablePort(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
    }

    @AfterTest
    fun stopCircuit() {
        stopSimulation()
    }

    @Test
    fun shouldDriveBusOnlyAfterReadEdge() {
        write(ram.getChipSelectInput(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        assertTrue(bus.signal!!.isFullyUndefined)

        clock(ram)
        assertEquals(signal(7UL), bus.signal)
    }

    @Test
    fun shouldHandOverBusBetweenRAMs() {
        write(ram.getChipSelectInput(), BW_1, 1UL)
        clock(ram)
        assertEquals(signal(7UL), bus.signal)

        write(ram.getChipSelectInput(), BW_1, 0UL)
        write(otherRam.getChipSelectInput(), BW_1, 1UL)
        clock(otherRam)
        assertEquals(signal(6UL), bus.signal)
        assertNull(bus.executionError)
    }

    @Test
    fun shouldReleaseBusForWriteAndWriteAtEdge() {
        write(ram.getChipSelectInput(), BW_1, 1UL)
        clock(ram)
        assertEquals(signal(7UL), bus.signal)

        write(ram.getWriteInput(), BW_1, 1UL)
        write(ram.getAddressInput(), BW_4, 2UL)
        write(driver.getInputPort(), BW_4, 3UL)
        write(driver.getEnablePort(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        assertEquals(signal(3UL), bus.signal)
        assertNull(bus.executionError)

        clock(ram)
        assertEquals(3UL, ram.read(2))
    }

    @Test
    fun shouldWriteParallelRAMs() {
        for (r in listOf(ram, otherRam)) {
            write(r.getChipSelectInput(), BW_1, 1UL)
            write(r.getWriteInput(), BW_1, 1UL)
            write(r.getAddressInput(), BW_4, 2UL)
        }
        write(driver.getInputPort(), BW_4, 5UL)
        write(driver.getEnablePort(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        for (r in listOf(ram, otherRam)) {
            write(r.getClockInput(), BW_1, 1UL)
        }
        proceedUntilQueueIsEmpty()
        assertEquals(5UL, ram.read(2))
        assertEquals(5UL, otherRam.read(2))
    }

    private fun clock(r: SynchronousRAM) {
        write(r.getClockInput(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        write(r.getClockInput(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
    }

    private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
        port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
    }

    private fun signal(value: ULong) = DigitalSignalFactory.of(BW_4, value)
}
