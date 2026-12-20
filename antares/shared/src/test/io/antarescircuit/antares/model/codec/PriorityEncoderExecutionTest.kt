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
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PriorityEncoderExecutionTest {

    private val setup = mock<SignalHandler>(MockMode.autofill)
    private lateinit var handler: ForwardSignalHandler

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
        handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
    }

    @Test
    fun shouldDescribeOnlyEnableAndOutputsInBothInputModes() {
        with(PriorityEncoder()) {
            for (combined in listOf(false, true)) {
                combineInputBits = combined
                assertTrue(inputPorts.all { it.description.value.isNullOrBlank() })
                for (pin in listOf(enable, output, valid)) {
                    assertTrue(!pin.description.value.isNullOrBlank())
                }
            }
        }
    }

    @Test
    fun shouldEncodeTheHighestSetBitOnSeparatePinsAndOnABus() {
        for (bits in 1..16) {
            for (combined in listOf(false, true)) {
                with(PriorityEncoder()) {
                    inputBitsCount = PortCount.of(bits)
                    combineInputBits = combined
                    assertEquals(if (combined) 1 else bits, inputPorts.size)
                    assertEquals(if (combined) bits else 1, inputPorts.first().bitWidth.width)
                    val width = when (bits) {
                        in 1..2 -> 1
                        in 3..4 -> 2
                        in 5..8 -> 3
                        else -> 4
                    }
                    assertEquals(BitWidth.of(width), output.bitWidth)
                    executionInitialize(setup)
                    enable.setIncomingSignal(DigitalSignalFactory.of(true), setup)
                    inputPorts.forEach { it.setIncomingSignal(DigitalSignalFactory.of(it.bitWidth, 0L), setup) }
                    executionStart(handler)
                    assertEquals(DigitalSignalFactory.of(output.bitWidth, 0L), output.getOutgoingSignal())
                    assertEquals(DigitalSignalFactory.of(false), valid.getOutgoingSignal())

                    for (index in 0 until bits) {
                        val port = if (combined) inputPorts.single() else inputPorts[index]
                        val value = if (combined) (1L shl index) or 1L else 1L
                        port.setIncomingSignal(DigitalSignalFactory.of(port.bitWidth, value), handler)
                        assertEquals(DigitalSignalFactory.of(output.bitWidth, index.toLong()), output.getOutgoingSignal())
                        assertEquals(DigitalSignalFactory.of(true), valid.getOutgoingSignal())
                    }
                }
            }
        }
    }

    @Test
    fun shouldAlwaysEncodeWhenEnableIsHidden() {
        with(PriorityEncoder()) {
            assertEquals(false, useEnablePort)
            assertEquals(false, output.canBeUndefined)
            executionInitialize(setup)
            enable.setIncomingSignal(DigitalSignalFactory.error(BitWidth.BW_1), setup)
            inputPorts.forEach { it.setIncomingSignal(DigitalSignalFactory.of(false), setup) }
            executionStart(handler)
            assertEquals(DigitalSignalFactory.of(output.bitWidth, 0L), output.getOutgoingSignal())
            assertEquals(DigitalSignalFactory.of(false), valid.getOutgoingSignal())
            inputPorts[2].setIncomingSignal(DigitalSignalFactory.of(true), handler)
            assertEquals(DigitalSignalFactory.of(output.bitWidth, 2L), output.getOutgoingSignal())
            assertEquals(DigitalSignalFactory.of(true), valid.getOutgoingSignal())
        }
    }

    @Test
    fun shouldDisableOnlyTheIndexAndClearValidForEitherPolarity() {
        for (logic in Logic.entries) {
            with(PriorityEncoder()) {
                useEnablePort = true
                enableLogic = logic
                executionInitialize(setup)
                val active = DigitalSignalFactory.of(logic == Logic.POSITIVE)
                enable.setIncomingSignal(!active, setup)
                inputPorts.forEach { it.setIncomingSignal(DigitalSignalFactory.of(true), setup) }
                executionStart(handler)
                assertEquals(DigitalSignalFactory.undefined(output.bitWidth), output.getOutgoingSignal())
                assertEquals(DigitalSignalFactory.of(false), valid.getOutgoingSignal())
                enable.setIncomingSignal(active, handler)
                assertEquals(DigitalSignalFactory.of(output.bitWidth, 3L), output.getOutgoingSignal())
                assertEquals(DigitalSignalFactory.of(true), valid.getOutgoingSignal())
                inputPorts.last().setIncomingSignal(DigitalSignalFactory.of(false), handler)
                assertEquals(DigitalSignalFactory.of(output.bitWidth, 2L), output.getOutgoingSignal())
            }
        }
    }
}
