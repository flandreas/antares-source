package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.InputPort
import dev.mokkery.MockMode
import dev.mokkery.mock
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AsynchronousRAMCalculatorTest {

    private val calculator = AsynchronousRAMCalculator()
    private val signalHandler: SignalHandler = mock(MockMode.autofill)
    private val issues = mutableListOf<IssueImpl>()
    private val issueHandler: (IssueImpl) -> Unit = { issues.add(it) }

    init {
        AntaresTestRule.configure()
        BaseModule.eventBus.register(IssueImpl::class, issueHandler)
    }

    @AfterTest
    fun unregister() {
        BaseModule.eventBus.unregister(IssueImpl::class, issueHandler)
    }

    @Test
    fun shouldHaveActiveLowControls() {
        val ram = AsynchronousRAM()
        for (port in listOf(ram.getChipEnableInput(), ram.getOutputEnableInput(), ram.getWriteEnableInput())) {
            assertEquals(Logic.NEGATIVE, port.logic)
        }
        assertEquals(ram.getChipEnableInput(), ram.getChipSelectInput())
        assertEquals(listOf(1, 2, 3, 4, 5), listOf(ram.getAddressInput(), ram.getDataPort(), ram.getChipEnableInput(),
            ram.getOutputEnableInput(), ram.getWriteEnableInput()).map { it.portId })
    }

    @Test
    fun shouldOutputCellWhileReading() {
        val ram = createRam()
        ram.write(1, 99UL)

        setControls(ram, ce = false, oe = false, we = true, address = 1)

        assertEquals(signal(99), ram.getDataPort().getOutgoingSignal())
        assertEquals(1, ram.currentSelectedAddress)
    }

    @Test
    fun shouldReleaseDataWhenNotReading() {
        val ram = createRam()
        ram.write(1, 99UL)

        for ((ce, oe, we) in listOf(Triple(true, false, true), Triple(false, true, true), Triple(false, false, false))) {
            setControls(ram, ce = ce, oe = oe, we = we, address = 1)
            assertEquals(undefined(), ram.getDataPort().getOutgoingSignal(), "CE=$ce OE=$oe WE=$we")
        }
    }

    @Test
    fun shouldUndefineOutputForUndefinedAddress() {
        val ram = createRam()
        setControls(ram, ce = false, oe = false, we = true, address = 1)

        ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_8, Bit.Undefined), signalHandler)
        calculate(ram, ram.getAddressInput())

        assertEquals(undefined(), ram.getDataPort().getOutgoingSignal())
    }

    @Test
    fun shouldWriteWhenWriteEnableFallsWithDataPresent() {
        val ram = createRam()
        setControls(ram, ce = false, oe = true, we = true, address = 1)
        set(ram.getDataPort(), 7)
        calculate(ram, ram.getDataPort())
        assertEquals(0UL, ram.read(1))

        setLevel(ram, ram.getWriteEnableInput(), false)

        assertEquals(7UL, ram.read(1))
    }

    @Test
    fun shouldFollowDataWhileWritingAndKeepItAfterwards() {
        val ram = createRam()
        setControls(ram, ce = false, oe = true, we = false, address = 1)
        set(ram.getDataPort(), 3)
        calculate(ram, ram.getDataPort())
        set(ram.getDataPort(), 4)
        calculate(ram, ram.getDataPort())
        assertEquals(4UL, ram.read(1))

        setLevel(ram, ram.getWriteEnableInput(), true)
        set(ram.getDataPort(), 9)
        calculate(ram, ram.getDataPort())

        assertEquals(4UL, ram.read(1))
    }

    @Test
    fun shouldEndWriteWithChipEnable() {
        val ram = createRam()
        setControls(ram, ce = false, oe = true, we = false, address = 1)
        set(ram.getDataPort(), 3)
        calculate(ram, ram.getDataPort())

        setLevel(ram, ram.getChipEnableInput(), true)
        set(ram.getDataPort(), 9)
        calculate(ram, ram.getDataPort())

        assertEquals(3UL, ram.read(1))
    }

    @Test
    fun shouldCalculateRegardlessOfChangedPort() {
        for (changedPort in listOf(null, 1, 2, 3, 4, 5)) {
            val ram = createRam()
            ram.getChipEnableInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
            ram.getOutputEnableInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
            ram.getWriteEnableInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
            set(ram.getAddressInput(), 2)
            set(ram.getDataPort(), 6)

            calculate(ram, changedPort?.let { ram.getPort<Any>(it) as InputPort<*> })

            assertEquals(6UL, ram.read(2), "changed port $changedPort")
            assertEquals(undefined(), ram.getDataPort().getOutgoingSignal())
        }
    }

    @Test
    fun shouldNotWriteWhileControlsAreUndefined() {
        val ram = createRam()
        setControls(ram, ce = false, oe = true, we = true, address = 1)
        set(ram.getDataPort(), 7)

        ram.getWriteEnableInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_1, Bit.Undefined), signalHandler)
        calculate(ram, ram.getWriteEnableInput())
        assertEquals(0UL, ram.read(1))

        ram.getWriteEnableInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
        ram.getChipEnableInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_1, Bit.Undefined), signalHandler)
        calculate(ram, ram.getChipEnableInput())
        assertEquals(0UL, ram.read(1))
    }

    @Test
    fun shouldReportAddressChangeWhileWritingOncePerWrite() {
        val ram = createRam()
        setControls(ram, ce = false, oe = true, we = false, address = 1)
        set(ram.getDataPort(), 7)
        calculate(ram, ram.getDataPort())
        assertTrue(issues.isEmpty())

        set(ram.getAddressInput(), 2)
        calculate(ram, ram.getAddressInput())
        set(ram.getAddressInput(), 3)
        calculate(ram, ram.getAddressInput())
        assertEquals(1, issues.size)
        assertTrue(issues[0].description!!.contains("0x1"))
        assertTrue(issues[0].description!!.contains("0x2"))

        setLevel(ram, ram.getWriteEnableInput(), true)
        set(ram.getAddressInput(), 4)
        calculate(ram, ram.getAddressInput())
        setLevel(ram, ram.getWriteEnableInput(), false)
        assertEquals(1, issues.size)

        set(ram.getAddressInput(), 5)
        calculate(ram, ram.getAddressInput())
        assertEquals(2, issues.size)
    }

    @Test
    fun shouldNotReportAddressChangeWhileReading() {
        val ram = createRam()
        setControls(ram, ce = false, oe = false, we = true, address = 1)
        set(ram.getAddressInput(), 2)
        calculate(ram, ram.getAddressInput())

        assertTrue(issues.isEmpty())
    }

    private fun setControls(ram: AsynchronousRAM, ce: Boolean, oe: Boolean, we: Boolean, address: Long) {
        ram.getChipEnableInput().setIncomingSignal(DigitalSignalFactory.of(ce), signalHandler)
        ram.getOutputEnableInput().setIncomingSignal(DigitalSignalFactory.of(oe), signalHandler)
        ram.getWriteEnableInput().setIncomingSignal(DigitalSignalFactory.of(we), signalHandler)
        set(ram.getAddressInput(), address)
        calculate(ram, ram.getAddressInput())
    }

    private fun setLevel(ram: AsynchronousRAM, port: DigitalPort, level: Boolean) {
        port.setIncomingSignal(DigitalSignalFactory.of(level), signalHandler)
        calculate(ram, port)
    }

    private fun calculate(ram: AsynchronousRAM, port: InputPort<*>?) {
        calculator.calculate(ram, ram.createActorData(port), signalHandler)
    }

    private fun set(port: DigitalPort, value: Long) {
        port.setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, value), signalHandler)
    }

    private fun signal(value: Long) = DigitalSignalFactory.of(BitWidth.BW_8, value)

    private fun undefined() = DigitalSignalFactory.undefined(BitWidth.BW_8)

    private fun createRam(): AsynchronousRAM = AsynchronousRAM()
}
