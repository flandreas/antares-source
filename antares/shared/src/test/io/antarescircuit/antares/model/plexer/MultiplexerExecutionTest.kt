package io.antarescircuit.antares.model.plexer

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.gate.CurrentUndefinedGateInputBehavior
import io.antarescircuit.antares.model.gate.UndefinedGateInputBehavior
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MultiplexerExecutionTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldDriveFirstInputAtStartupWithoutAnInputChange() {
        with(Multiplexer()) {
            executionInitialize(handler)
            for (port in dataInputPorts + listOf(selector, enable)) {
                port.setIncomingSignal(DigitalSignalFactory.falseValue(port.bitWidth), handler)
            }
            // Only dispatch events requested by executionStart, not by the input setup.
            executionStart(ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed())))
            expect(0)
            assertEquals(dataInputPorts.first(), selectedInput)
        }
    }

    @Test
    fun shouldStayHighImpedanceUntilDataIsDrivenAndReturnToItWhenReleased() {
        for (width in listOf(BitWidth.BW_1, BitWidth.BW_8)) {
            with(Multiplexer()) {
                bitWidth = width
                executionInitialize(handler)
                selector.setIncomingSignal(DigitalSignalFactory.falseValue(selector.bitWidth), handler)
                enable.setIncomingSignal(DigitalSignalFactory.of(false), handler)
                executionStart(ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed())))
                val floating = DigitalSignalFactory.undefined(width)
                assertEquals(floating, output.getOutgoingSignal())
                drive(dataInputPorts[0], 0)
                expect(0)
                drive(dataInputPorts[0], floating)
                assertEquals(floating, output.getOutgoingSignal())
            }
        }
    }

    @Test
    fun shouldForwardOnlySelectedInputWithActiveLowEnable() {
        with(Multiplexer()) {
            start()
            assertEquals(BitWidth.of(2), selector.bitWidth)
            expect(0)
            drive(enable, 1)
            assertEquals(DigitalSignalFactory.undefined(bitWidth), output.getOutgoingSignal())
            drive(dataInputPorts[3], 1)
            drive(selector, 3)
            assertEquals(DigitalSignalFactory.undefined(bitWidth), output.getOutgoingSignal())
            drive(enable, 0)
            expect(1)
            drive(dataInputPorts[0], 1)
            drive(dataInputPorts[0], 0)
            expect(1)
            drive(dataInputPorts[3], 0)
            expect(0)
        }
    }

    @Test
    fun shouldRouteEveryAddressWithoutEnable() {
        for (bits in 1..6) {
            with(Multiplexer()) {
                bitWidth = BitWidth.BW_8
                selectorBitsCount = PortCount.of(bits)
                useEnablePort = false
                assertEquals(BitWidth.of(bits), selector.bitWidth)
                assertEquals(bitWidth, output.bitWidth)
                assertEquals(1 shl bits, dataInputPorts.size)
                start()
                drive(enable, DigitalSignalFactory.error(BitWidth.BW_1))
                dataInputPorts.forEachIndexed { index, port ->
                    assertEquals(bitWidth, port.bitWidth)
                    drive(port, 0x80L + index)
                }
                for (index in dataInputPorts.indices) {
                    drive(selector, index.toLong())
                    expect(0x80L + index)
                }
            }
        }
    }

    @Test
    fun shouldKeepRoutingWithoutEnableAfterCloning() {
        val original = Multiplexer().apply {
            selectorBitsCount = PortCount.ONE
            bitWidth = BitWidth.BW_16
            useEnablePort = false
        }
        with(StorableCloner.clone(original)) {
            assertEquals(false, output.canBeUndefined)
            start()
            drive(enable, 1)
            drive(selector, 1)
            drive(dataInputPorts[1], 0xCAFE)
            expect(0xCAFE)
        }
    }

    @Test
    fun shouldIsolateErrorsWhileDisabledAndPropagateSelectedErrors() {
        with(Multiplexer()) {
            enableLogic = Logic.POSITIVE
            bitWidth = BitWidth.BW_16
            start()
            drive(dataInputPorts[0], 0xBEEF)
            drive(dataInputPorts[1], DigitalSignalFactory.error(bitWidth))
            expect(0xBEEF)
            drive(selector, 1)
            assertEquals(DigitalSignalFactory.error(bitWidth), output.getOutgoingSignal())
            drive(enable, 0)
            drive(selector, DigitalSignalFactory.error(selector.bitWidth))
            assertEquals(DigitalSignalFactory.undefined(bitWidth), output.getOutgoingSignal())
            drive(enable, 1)
            assertEquals(DigitalSignalFactory.error(bitWidth), output.getOutgoingSignal())
            drive(selector, 0)
            expect(0xBEEF)
            drive(enable, DigitalSignalFactory.error(enable.bitWidth))
            assertEquals(DigitalSignalFactory.error(bitWidth), output.getOutgoingSignal())
        }
    }

    @Test
    fun shouldResolveFloatingInputsUsingGatePreferences() {
        val previous = CurrentUndefinedGateInputBehavior.value
        try {
            CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs1
            with(Multiplexer()) {
                start()
                drive(selector, DigitalSignalFactory.undefined(selector.bitWidth))
                expect(1)
                drive(dataInputPorts[3], 0)
                expect(0)
                drive(enable, DigitalSignalFactory.undefined(enable.bitWidth))
                assertEquals(DigitalSignalFactory.undefined(bitWidth), output.getOutgoingSignal())
            }
        } finally {
            CurrentUndefinedGateInputBehavior.value = previous
        }
    }

    private fun Multiplexer.start() {
        executionInitialize(handler)
        selector.setIncomingSignal(DigitalSignalFactory.falseValue(selector.bitWidth), handler)
        enable.setIncomingSignal(DigitalSignalFactory.of(enableLogic.evaluate(true)), handler)
        dataInputPorts.first().setIncomingSignal(DigitalSignalFactory.falseValue(bitWidth), handler)
        executionStart(ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed())))
    }

    private fun Multiplexer.drive(port: DigitalPort, value: Long) =
        drive(port, DigitalSignalFactory.of(port.bitWidth, value))

    private fun Multiplexer.drive(port: DigitalPort, signal: DigitalSignal) {
        port.setIncomingSignal(signal, handler)
        act(handler, createActorData(port))
    }

    private fun Multiplexer.expect(value: Long) {
        assertEquals(DigitalSignalFactory.of(bitWidth, value), output.getOutgoingSignal())
    }
}
