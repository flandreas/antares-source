package io.antarescircuit.antares.model.plexer

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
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
import kotlin.test.assertNull
import kotlin.test.assertSame

class DemultiplexerExecutionTest {

    private val setup = mock<SignalHandler>(MockMode.autofill)
    private lateinit var handler: ForwardSignalHandler

    @BeforeTest
    fun configure() {
        AntaresTestRule.configure()
        handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
    }

    private fun Demultiplexer.start(value: DigitalSignal) {
        executionInitialize(setup)
        input.setIncomingSignal(value, setup)
        selector.setIncomingSignal(DigitalSignalFactory.falseValue(selector.bitWidth), setup)
        enable.setIncomingSignal(DigitalSignalFactory.of(enableLogic.evaluate(true)), setup)
        executionStart(handler)
    }

    private fun Demultiplexer.expectRoute(index: Int, value: DigitalSignal) {
        assertSame(dataOutputPorts[index], selectedOutput)
        dataOutputPorts.forEachIndexed { i, port ->
            val expected = if (i == index) value else DigitalSignalFactory.falseValue(bitWidth)
            assertEquals(expected, port.getOutgoingSignal(), "O$i when S = $index")
        }
    }

    private fun Demultiplexer.expectAll(value: DigitalSignal) {
        assertNull(selectedOutput)
        dataOutputPorts.forEach { assertEquals(value, it.getOutgoingSignal(), it.name) }
    }

    @Test
    fun shouldRouteFullWordAtStartupAndClearPreviousOutputForEveryAddress() {
        for (bits in 1..6) {
            with(Demultiplexer()) {
                bitWidth = BitWidth.BW_16
                selectorBitsCount = PortCount.of(bits)
                assertEquals(1 shl bits, dataOutputPorts.size)
                assertEquals(bits, selector.bitWidth.width)
                assertEquals(bitWidth, input.bitWidth)
                val word = DigitalSignalFactory.of(bitWidth, 0xBEEFL)
                start(word)
                expectRoute(0, word)
                for (index in 1 until dataOutputPorts.size) {
                    selector.setIncomingSignal(DigitalSignalFactory.of(selector.bitWidth, index.toLong()), handler)
                    expectRoute(index, word)
                }
            }
        }
    }

    @Test
    fun shouldDisableAllOutputsAndResumeAtLatestAddressWithEitherPolarity() {
        for (logic in Logic.entries) {
            with(Demultiplexer()) {
                enableLogic = logic
                start(DigitalSignalFactory.of(false))
                val active = DigitalSignalFactory.of(logic == Logic.POSITIVE)
                enable.setIncomingSignal(!active, handler)
                selector.setIncomingSignal(DigitalSignalFactory.of(selector.bitWidth, 2L), handler)
                input.setIncomingSignal(DigitalSignalFactory.of(true), handler)
                expectAll(DigitalSignalFactory.undefined(bitWidth))
                enable.setIncomingSignal(active, handler)
                expectRoute(2, DigitalSignalFactory.of(true))
            }
        }
    }

    @Test
    fun shouldPreserveConfigurationAndIgnoreOmittedEnableAfterCloning() {
        val original = Demultiplexer().apply {
            useEnablePort = false
            selectorBitsCount = PortCount.THREE
            bitWidth = BitWidth.BW_8
            enableLogic = Logic.POSITIVE
        }
        with(StorableCloner.clone(original)) {
            assertEquals(Logic.POSITIVE, enableLogic)
            assertEquals(8, dataOutputPorts.size)
            val value = DigitalSignalFactory.of(BitWidth.BW_8, 0xA5L)
            start(value)
            enable.setIncomingSignal(DigitalSignalFactory.error(enable.bitWidth), handler)
            expectRoute(0, value)
        }
    }

    @Test
    fun shouldLimitFloatingDataAndDataErrorsToSelectedOutput() {
        with(Demultiplexer()) {
            val floating = DigitalSignalFactory.undefined(bitWidth)
            val error = DigitalSignalFactory.error(bitWidth)
            start(floating)
            expectRoute(0, floating)
            input.setIncomingSignal(error, handler)
            expectRoute(0, error)
            selector.setIncomingSignal(DigitalSignalFactory.error(selector.bitWidth), handler)
            expectAll(error)
            enable.setIncomingSignal(DigitalSignalFactory.of(true), handler)
            expectAll(floating)
            enable.setIncomingSignal(error, handler)
            expectAll(error)
        }
    }
}
