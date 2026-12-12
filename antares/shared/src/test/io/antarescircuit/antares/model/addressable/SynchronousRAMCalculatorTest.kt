package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode
import dev.mokkery.mock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SynchronousRAMCalculatorTest {

    private val calculator = SynchronousRAMCalculator()
    private val signalHandler: SignalHandler = mock(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldWriteAtRisingEdge() {
        val ram = createRam()
        setControls(ram, cs = true, wr = true, address = 1)
        set(ram.getDataPort(), 99)

        risingEdge(ram)

        assertEquals(99UL, ram.read(1))
    }

    @Test
    fun shouldNotWriteWhenNotSelected() {
        val ram = createRam()
        setControls(ram, cs = false, wr = true, address = 1)
        set(ram.getDataPort(), 99)

        risingEdge(ram)

        assertEquals(0UL, ram.read(1))
    }

    @Test
    fun shouldNotWriteAtFallingEdge() {
        val ram = createRam()
        setControls(ram, cs = true, wr = true, address = 1)
        set(ram.getDataPort(), 99)
        ram.getClockInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)

        calculator.calculate(ram, ram.createActorData(ram.getClockInput()), signalHandler)

        assertEquals(0UL, ram.read(1))
    }

    @Test
    fun shouldWriteDataSampledAtEdge() {
        val ram = createRam()
        setControls(ram, cs = true, wr = true, address = 1)
        set(ram.getDataPort(), 99)
        ram.getClockInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        val edge = ram.createActorData(ram.getClockInput())
        set(ram.getDataPort(), 5)
        set(ram.getAddressInput(), 2)

        calculator.calculate(ram, edge, signalHandler)

        assertEquals(99UL, ram.read(1))
        assertEquals(0UL, ram.read(2))
    }

    @Test
    fun shouldNotOutputReadDataBeforeEdge() {
        val ram = createRam()
        ram.write(1, 99UL)
        setControls(ram, cs = true, wr = false, address = 1)

        calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

        assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldOutputReadDataAfterEdge() {
        val ram = createRam()
        ram.write(1, 99UL)
        setControls(ram, cs = true, wr = false, address = 1)

        risingEdge(ram)

        assertEquals(signal(99), ram.getDataPort().getOutgoingSignal())
        assertEquals(1, ram.currentSelectedAddress)
    }

    @Test
    fun shouldKeepOutputWhenAddressChangesWithoutEdge() {
        val ram = createRam()
        ram.write(1, 99UL)
        ram.write(2, 5UL)
        setControls(ram, cs = true, wr = false, address = 1)
        risingEdge(ram)

        set(ram.getAddressInput(), 2)
        calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

        assertEquals(signal(99), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldReleaseSharedDataWhileWriteIsSet() {
        val ram = createRam()
        ram.write(1, 99UL)
        setControls(ram, cs = true, wr = false, address = 1)
        risingEdge(ram)

        ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        calculator.calculate(ram, ram.createActorData(ram.getWriteInput()), signalHandler)

        assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldReleaseSharedDataWhenDeselected() {
        val ram = createRam()
        ram.write(1, 99UL)
        setControls(ram, cs = true, wr = false, address = 1)
        risingEdge(ram)

        ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        calculator.calculate(ram, ram.createActorData(ram.getChipSelectInput()), signalHandler)

        assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())

        ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        calculator.calculate(ram, ram.createActorData(ram.getChipSelectInput()), signalHandler)

        assertEquals(signal(99), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldKeepRegisterAtEdgeWhileNotSelected() {
        val ram = createRam(separateDataPorts = true)
        ram.write(1, 99UL)
        ram.write(2, 5UL)
        setControls(ram, cs = true, wr = false, address = 1)
        risingEdge(ram)

        setControls(ram, cs = false, wr = false, address = 2)
        risingEdge(ram)

        assertEquals(signal(99), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldUndefineRegisterWhenControlsAreUndefinedAtEdge() {
        val ram = createRam(separateDataPorts = true)
        ram.write(1, 99UL)
        setControls(ram, cs = true, wr = false, address = 1)
        risingEdge(ram)

        ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_1, Bit.Undefined), signalHandler)
        set(ram.getDataInput()!!, 7)
        risingEdge(ram)

        assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
        assertEquals(99UL, ram.read(1))
    }

    @Test
    fun shouldOutputWrittenDataWithSeparateDataPorts() {
        val ram = createRam(separateDataPorts = true)
        setControls(ram, cs = true, wr = true, address = 1)
        set(ram.getDataInput()!!, 42)

        risingEdge(ram)

        assertEquals(42UL, ram.read(1))
        assertEquals(signal(42), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldKeepPortIdsIndependentOfOptions() {
        val shared = SynchronousRAM()
        val separate = SynchronousRAM(separateDataPorts = true)

        for (ram in listOf(shared, separate)) {
            assertEquals(1, ram.getAddressInput().portId)
            assertEquals(2, ram.getDataPort().portId)
            assertEquals(3, ram.getChipSelectInput().portId)
            assertEquals(4, ram.getWriteInput().portId)
            assertEquals(5, ram.getClockInput().portId)
        }
        assertNull(shared.getDataInput())
        assertEquals(6, separate.getDataInput()!!.portId)

        separate.separateDataPorts = false
        separate.separateDataPorts = true
        assertEquals(6, separate.getDataInput()!!.portId)
    }

    private fun risingEdge(ram: SynchronousRAM) {
        ram.getClockInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        calculator.calculate(ram, ram.createActorData(ram.getClockInput()), signalHandler)
        ram.getClockInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
        calculator.calculate(ram, ram.createActorData(ram.getClockInput()), signalHandler)
    }

    private fun setControls(ram: SynchronousRAM, cs: Boolean, wr: Boolean, address: Long) {
        ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(cs), signalHandler)
        ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(wr), signalHandler)
        set(ram.getAddressInput(), address)
    }

    private fun set(port: DigitalPort, value: Long) {
        port.setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, value), signalHandler)
    }

    private fun signal(value: Long) = DigitalSignalFactory.of(BitWidth.BW_8, value)

    private fun createRam(separateDataPorts: Boolean = false): SynchronousRAM {
        val ram = SynchronousRAM(separateDataPorts)
        ram.addressWidth = BitWidth.BW_8
        ram.dataWidth = BitWidth.BW_8
        return ram
    }
}
