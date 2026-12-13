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
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.gate.TriStateBufferGateView
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * An [AsynchronousRAM] whose D sits on one bus with a tri-state driver, as in a CPU's data memory
 * written with a strobe on WE while address and data are set up before.
 */
class AsynchronousRAMBusTest : AbstractStandardLibraryBasedCircuitTest() {

    private lateinit var ram: AsynchronousRAM
    private lateinit var driver: TriStateBufferGate
    private lateinit var bus: Net<DigitalSignal>

    override fun createCircuit(): GraphView {
        val builder = TestCircuitBuilder("Asynchronous RAM on a bus", styleProvider, eventBus)
        val ramView = builder.addVerticeView(AsynchronousRAMView())
        ram = ramView.model
        ram.addressWidth = BW_4
        ram.dataWidth = BW_4
        val driverView = builder.addVerticeView(TriStateBufferGateView(styleProvider, TriStateBufferGate(BW_4)))
        driver = driverView.model
        bus = builder.connect(driverView, driver.getOutput(), ramView, ram.getDataPort()).model
        return builder.build()
    }

    override fun setup() {
        super.setup()
        startSimulation(1000L)
        ram.write(1, 7UL)
        write(ram.getChipEnableInput(), BW_1, 0UL)
        write(ram.getOutputEnableInput(), BW_1, 0UL)
        write(ram.getWriteEnableInput(), BW_1, 1UL)
        write(ram.getAddressInput(), BW_4, 1UL)
        write(driver.getEnablePort(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
    }

    @AfterTest
    fun stopCircuit() {
        stopSimulation()
    }

    @Test
    fun shouldDriveBusWhileReading() {
        assertEquals(signal(7UL), bus.signal)
    }

    @Test
    fun shouldWriteWithStrobeWhileOutputEnableStaysLow() {
        // Address and data are set up before the strobe; WE overrides OE, so the RAM never drives against the driver
        write(ram.getAddressInput(), BW_4, 2UL)
        write(driver.getInputPort(), BW_4, 3UL)
        write(driver.getEnablePort(), BW_1, 1UL)
        write(ram.getWriteEnableInput(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
        assertEquals(signal(3UL), bus.signal)
        assertNull(bus.executionError)

        write(ram.getWriteEnableInput(), BW_1, 1UL)
        write(driver.getEnablePort(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
        assertEquals(3UL, ram.read(2))
        assertEquals(signal(3UL), bus.signal)
        assertNull(bus.executionError)
    }

    @Test
    fun shouldKeepDataPresentWhenStrobeEnds() {
        write(ram.getOutputEnableInput(), BW_1, 1UL)
        write(ram.getAddressInput(), BW_4, 2UL)
        write(driver.getInputPort(), BW_4, 3UL)
        write(driver.getEnablePort(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        write(ram.getWriteEnableInput(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
        write(driver.getInputPort(), BW_4, 5UL)
        proceedUntilQueueIsEmpty()

        // The data changes in the same step as the strobe ends; the RAM keeps the data present until then
        write(ram.getWriteEnableInput(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        write(driver.getInputPort(), BW_4, 9UL)
        proceedUntilQueueIsEmpty()

        assertEquals(5UL, ram.read(2))
    }

    @Test
    fun shouldReleaseBusWhenChipIsDisabled() {
        write(ram.getChipEnableInput(), BW_1, 1UL)
        write(driver.getInputPort(), BW_4, 3UL)
        write(driver.getEnablePort(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()

        assertEquals(signal(3UL), bus.signal)
        assertNull(bus.executionError)
        assertEquals(7UL, ram.read(1))
    }

    @Test
    fun shouldReadAgainAfterWrite() {
        write(ram.getOutputEnableInput(), BW_1, 1UL)
        write(driver.getInputPort(), BW_4, 4UL)
        write(driver.getEnablePort(), BW_1, 1UL)
        write(ram.getWriteEnableInput(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()
        write(ram.getWriteEnableInput(), BW_1, 1UL)
        proceedUntilQueueIsEmpty()
        write(driver.getEnablePort(), BW_1, 0UL)
        write(ram.getOutputEnableInput(), BW_1, 0UL)
        proceedUntilQueueIsEmpty()

        assertEquals(signal(4UL), bus.signal)
        assertTrue(ram.getDataPort().getOutgoingSignal() == signal(4UL))
    }

    private fun write(port: DigitalPort, bitWidth: BitWidth, value: ULong) {
        port.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), scheduler)
    }

    private fun signal(value: ULong) = DigitalSignalFactory.of(BW_4, value)
}
