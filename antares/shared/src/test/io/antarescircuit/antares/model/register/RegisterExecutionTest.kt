package io.antarescircuit.antares.model.register

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RegisterExecutionTest {

    private val handler = mock<SignalHandler>(MockMode.autofill)

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldSampleDataAndEnableAtClockArrival() {
        with(Register()) {
            start()
            assertEquals(BitWidth.BW_8, dataInput.bitWidth)
            expect(0)
            driveData(0xA5)
            drive(writeEnable, false)
            expect(0)
            clock.setIncomingSignal(DigitalSignalFactory.of(true), handler)
            val edge = createActorData(clock)
            dataInput.setIncomingSignal(DigitalSignalFactory.of(bitWidth, 0x12L), handler)
            writeEnable.setIncomingSignal(DigitalSignalFactory.of(true), handler)
            act(handler, edge)
            expect(0xA5)
            drive(clock, false)
            drive(clock, true)
            drive(writeEnable, false)
            expect(0xA5)
            drive(clock, false)
            expect(0xA5)
            drive(clock, true)
            expect(0x12)
        }
    }

    @Test
    fun shouldCaptureWhileOutputIsDisabledAndHonorActiveLowControls() {
        with(Register()) {
            bitWidth = BitWidth.BW_16
            useOutputEnable = true
            clockLogic = NEGATIVE
            clearLogic = NEGATIVE
            start()
            driveData(0xBEEF)
            drive(writeEnable, false)
            drive(clock, false)
            assertEquals(DigitalSignalFactory.undefined(bitWidth), dataOutput.getOutgoingSignal())
            drive(outputEnable, false)
            expect(0xBEEF)
            drive(outputEnable, true)
            assertEquals(DigitalSignalFactory.undefined(bitWidth), dataOutput.getOutgoingSignal())
            drive(outputEnable, false)
            expect(0xBEEF)
            drive(clear, false)
            expect(0)
            drive(clock, true)
            drive(clock, false)
            drive(clear, true)
            expect(0)
        }
    }

    @Test
    fun shouldTransferOnlyTheEnabledSampleOnOppositeEdge() {
        with(Register()) {
            masterSlave = true
            start()
            drive(writeEnable, false)
            driveData(42)
            drive(clock, true)
            driveData(13)
            drive(writeEnable, true)
            expect(0)
            drive(clock, false)
            expect(42)
            drive(clock, true)
            drive(writeEnable, false)
            drive(clock, false)
            expect(42)
            drive(clock, true)
            drive(clear, true)
            expect(0)
            drive(clear, false)
            drive(clock, false)
            expect(0)
        }
    }

    @Test
    fun shouldIgnoreInitializationEdgesAndResetBothStagesOnRestart() {
        with(Register()) {
            masterSlave = true
            start()
            driveData(7)
            drive(writeEnable, false)
            every { handler.isInitializationEvent } returns true
            drive(clock, true)
            every { handler.isInitializationEvent } returns false
            drive(clock, false)
            expect(0)
            drive(clock, true)
            drive(clock, false)
            expect(7)
            driveData(9)
            drive(clock, true)
            executionStopped(handler)
            start()
            expect(0)
            drive(clock, true)
            drive(clock, false)
            expect(0)
        }
    }

    private fun Register.start() {
        executionInitialize(handler)
        for (port in listOf(clock, writeEnable, outputEnable, clear)) {
            port.setIncomingSignal(DigitalSignalFactory.of(port.logic.evaluate(false)), handler)
        }
        executionStart(handler)
        act(handler, createActorData(null))
    }

    private fun Register.drive(port: DigitalPort, level: Boolean) {
        port.setIncomingSignal(DigitalSignalFactory.of(level), handler)
        act(handler, createActorData(port))
    }

    private fun Register.driveData(value: Long) {
        dataInput.setIncomingSignal(DigitalSignalFactory.of(bitWidth, value), handler)
        act(handler, createActorData(dataInput))
    }

    private fun Register.expect(value: Long) {
        assertEquals(DigitalSignalFactory.of(bitWidth, value), dataOutput.getOutgoingSignal())
    }
}
