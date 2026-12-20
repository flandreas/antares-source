package io.antarescircuit.antares.model.codec

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DecoderExecutionTest {

    private val setup = mock<SignalHandler>(MockMode.autofill)
    private lateinit var handler: ForwardSignalHandler

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
        handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
    }

    @Test
    fun shouldDescribeEnableSelectorsAndOutputsInBothInputModes() {
        with(Decoder()) {
            for (combined in listOf(false, true)) {
                combineSelectBits = combined
                assertTrue(!enable.description.value.isNullOrBlank())
                assertTrue(selectPorts.all { !it.description.value.isNullOrBlank() })
                assertTrue(outputPorts.all { !it.description.value.isNullOrBlank() })
            }
        }
    }

    @Test
    fun shouldDecodeEveryAddressOnSeparatePinsAndOnABus() {
        for (bits in 1..6) {
            for (combined in listOf(false, true)) {
                with(Decoder()) {
                    selectorBitsCount = PortCount.of(bits)
                    combineSelectBits = combined
                    assertEquals(if (combined) 1 else bits, selectPorts.size)
                    assertEquals(1 shl bits, outputPorts.size)
                    assertEquals(outputPorts.indices.map { it.toString() }, outputPorts.map { it.name })
                    executionInitialize(setup)
                    enable.setIncomingSignal(DigitalSignalFactory.of(true), setup)
                    for (address in outputPorts.indices) {
                        selectPorts.forEachIndexed { index, port ->
                            val value = if (combined) address else (address shr index) and 1
                            val signal = DigitalSignalFactory.of(port.bitWidth, value.toLong())
                            port.setIncomingSignal(signal, if (address == 0) setup else handler)
                        }
                        if (address == 0) executionStart(handler)
                        outputPorts.forEachIndexed { index, port ->
                            assertEquals(DigitalSignalFactory.of(index == address), port.getOutgoingSignal(), "Output $index at $address")
                        }
                    }
                }
            }
        }
    }

    @Test
    fun shouldDriveZeroOrHighImpedanceWhenDisabledWithEitherPolarity() {
        for (logic in Logic.entries) {
            for (triState in listOf(false, true)) {
                with(Decoder()) {
                    useEnablePort = true
                    enableLogic = logic
                    triStateOutputs = triState
                    executionInitialize(setup)
                    val active = DigitalSignalFactory.of(logic == Logic.POSITIVE)
                    enable.setIncomingSignal(active, setup)
                    selectPorts.forEach { it.setIncomingSignal(DigitalSignalFactory.of(true), setup) }
                    executionStart(handler)
                    assertEquals(DigitalSignalFactory.of(true), outputPorts.last().getOutgoingSignal())
                    enable.setIncomingSignal(!active, handler)
                    val disabled = if (triState) DigitalSignalFactory.undefined(BitWidth.BW_1) else DigitalSignalFactory.of(false)
                    outputPorts.forEach { assertEquals(disabled, it.getOutgoingSignal()) }
                    enable.setIncomingSignal(active, handler)
                    assertEquals(DigitalSignalFactory.of(true), outputPorts.last().getOutgoingSignal())
                }
            }
        }
    }

    @Test
    fun shouldRestoreSettingsAndIgnoreHiddenEnable() {
        val original = Decoder().apply {
            selectorBitsCount = PortCount.SIX
            combineSelectBits = true
            assertEquals(false, useEnablePort)
            enableLogic = Logic.NEGATIVE
            triStateOutputs = true
        }
        with(StorableCloner.clone(original)) {
            assertEquals(Logic.NEGATIVE, enableLogic)
            assertEquals(true, triStateOutputs)
            assertEquals(false, useEnablePort)
            assertEquals(64, outputPorts.size)
            executionInitialize(setup)
            enable.setIncomingSignal(DigitalSignalFactory.error(BitWidth.BW_1), setup)
            val bus = selectPorts.single()
            bus.setIncomingSignal(DigitalSignalFactory.of(bus.bitWidth, 63L), setup)
            executionStart(handler)
            assertEquals(DigitalSignalFactory.of(true), outputPorts.last().getOutgoingSignal())
        }
    }
}
