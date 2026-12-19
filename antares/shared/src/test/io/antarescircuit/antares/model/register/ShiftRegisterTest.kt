package io.antarescircuit.antares.model.register

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.PortType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ShiftRegisterTest {
    private val handler: SignalHandler = mock(MockMode.autofill)

    init {
        AntaresTestRule.configure()
    }

    private val register = ShiftRegister(3)

    private fun start() = with(register) {
        executionInitialize(handler)
        set(resetInput, resetLogic == NEGATIVE)
        set(enableInput, false)
        set(clockInput, false)
        executionStart(handler)
        act(handler, createActorData(null))
    }

    private fun set(port: DigitalPort, high: Boolean) {
        port.setIncomingSignal(DigitalSignalFactory.of(high), handler)
        register.act(handler, register.createActorData(port))
    }

    private fun tick() {
        set(register.clockInput, true)
        set(register.clockInput, false)
    }

    private fun assertStages(expected: String) = with(register) {
        expected.forEachIndexed { index, bit ->
            assertEquals(bit == '1', stageValue(index))
            if (parallelOutput) assertEquals(stageValue(index), getDataOutput(index).getOutgoingSignal()!!.bitAt(0).isSet)
        }
    }

    @Test
    fun shouldShiftRightAndResetEvenWhenClockIsInhibited() = with(register) {
        start()
        set(serialLeft, true)
        tick()
        assertStages("100")
        set(serialLeft, false)
        tick()
        tick()
        assertStages("001")
        assertTrue(serialLeft.getOutgoingSignal()!!.isFullyUndefined)
        assertTrue(serialRight.getOutgoingSignal()!!.bitAt(0).isSet)
        set(enableInput, true)
        tick()
        assertStages("001")
        set(resetInput, true)
        assertStages("000")
    }

    @Test
    fun shouldSwapSerialDriversWithoutWaitingForClock() = with(register) {
        shiftDirection = true
        parallelOutput = false
        start()
        set(directionInput, false)
        set(serialLeft, true)
        tick()
        set(directionInput, true)
        assertTrue(serialRight.getOutgoingSignal()!!.isFullyUndefined)
        assertTrue(serialLeft.getOutgoingSignal()!!.bitAt(0).isSet)
        set(serialRight, true)
        tick()
        assertStages("001")
        set(serialRight, false)
        tick()
        assertStages("010")
    }

    @Test
    fun shouldLoadOnlyOnEnabledFallingEdgeAndHonorInvertedControls() = with(register) {
        parallelLoad = true
        clockLogic = NEGATIVE
        resetLogic = NEGATIVE
        shiftLoadLogic = NEGATIVE
        start()
        set(shiftLoadInput, false)
        repeat(3) { set(getDataInput(it), it != 1) }
        set(enableInput, true)
        tick()
        set(enableInput, false)
        set(clockInput, true)
        assertStages("000")
        set(clockInput, false)
        assertStages("101")
        set(shiftLoadInput, true)
        set(serialLeft, false)
        tick()
        assertStages("010")
        set(resetInput, false)
        assertStages("000")
    }

    @Test
    fun shouldSampleParallelDataAtClockChange() = with(register) {
        parallelLoad = true
        start()
        set(shiftLoadInput, true)
        repeat(3) { set(getDataInput(it), it == 1) }
        clockInput.setIncomingSignal(DigitalSignalFactory.of(true), handler)
        val edge = createActorData(clockInput)
        set(getDataInput(1), false)
        set(enableInput, true)
        act(handler, edge)
        assertStages("010")
    }

    @Test
    fun shouldIgnoreInitializationEdgesAndClearOnRestart() = with(register) {
        start()
        set(serialLeft, true)
        every { handler.isInitializationEvent } returns true
        tick()
        assertStages("000")
        every { handler.isInitializationEvent } returns false
        tick()
        assertStages("100")
        executionStopped(handler)
        start()
        assertStages("000")
    }

    @Test
    fun shouldUseBidirectionalPortsOnlyWithDirectionControl() = with(register) {
        assertEquals(PortType.INPUT, serialLeft.portType)
        assertEquals(PortType.OUTPUT, serialRight.portType)
        shiftDirection = true
        assertEquals(PortType.INOUT, serialLeft.portType)
        assertEquals(PortType.INOUT, serialRight.portType)
        shiftDirection = false
        assertEquals(PortType.INPUT, serialLeft.portType)
        assertEquals(PortType.OUTPUT, serialRight.portType)
        assertTrue(!serialRight.canBeUndefined)
    }

    @Test
    fun shouldShiftRightWithOpenDirectionAndPositiveEnable() = with(register) {
        shiftDirection = true
        enableLogic = POSITIVE
        start()
        set(serialLeft, true)
        tick()
        assertStages("000")
        set(enableInput, true)
        tick()
        assertStages("100")
        assertTrue(serialLeft.getOutgoingSignal()!!.isFullyUndefined)
    }

    @Test
    fun shouldDescribeControlLevelsAndSerialRoles() = with(register) {
        parallelLoad = true
        val pins = listOf(clockInput, enableInput, resetInput, shiftLoadInput, serialLeft, serialRight)
        val initial = pins.map { it.description.value }
        assertTrue(initial.all { !it.isNullOrBlank() })
        shiftDirection = true
        assertTrue(!directionInput.description.value.isNullOrBlank())
        clockLogic = NEGATIVE
        enableLogic = POSITIVE
        resetLogic = NEGATIVE
        shiftLoadLogic = NEGATIVE
        pins.forEachIndexed { index, pin ->
            assertTrue(!pin.description.value.isNullOrBlank())
            assertTrue(pin.description.value != initial[index])
        }
        shiftDirection = false
        assertEquals(initial.takeLast(2), listOf(serialLeft.description.value, serialRight.description.value))
    }

    @Test
    fun shouldMatchControlNamesToLogic() = with(register) {
        assertEquals("!E", enableInput.name)
        clockLogic = NEGATIVE
        resetLogic = NEGATIVE
        enableLogic = POSITIVE
        assertEquals("!(CLK)", clockInput.name)
        assertEquals("!R", resetInput.name)
        assertEquals("E", enableInput.name)
        clockLogic = POSITIVE
        resetLogic = POSITIVE
        enableLogic = NEGATIVE
        assertEquals("CLK", clockInput.name)
        assertEquals("R", resetInput.name)
        assertEquals("!E", enableInput.name)
    }

    @Test
    fun shouldSampleCombinedInputAndShiftStageZeroTowardHigherBits() = with(register) {
        combineDataBits = true
        parallelLoad = true
        start()
        val input = getDataInput(0)
        val output = getDataOutput(0)
        set(shiftLoadInput, true)
        input.setIncomingSignal(DigitalSignalFactory.of(input.bitWidth, 3UL), handler)
        clockInput.setIncomingSignal(DigitalSignalFactory.of(true), handler)
        val edge = createActorData(clockInput)
        input.setIncomingSignal(DigitalSignalFactory.of(input.bitWidth, 0UL), handler)
        act(handler, edge)
        assertEquals(3UL, output.getOutgoingSignal()!!.toLong())
        assertTrue(stageValue(0))
        assertTrue(!stageValue(2))
        set(clockInput, false)
        set(shiftLoadInput, false)
        set(serialLeft, false)
        tick()
        assertEquals(6UL, output.getOutgoingSignal()!!.toLong())
        assertTrue(serialRight.getOutgoingSignal()!!.bitAt(0).isSet)
        set(resetInput, true)
        assertEquals(0UL, output.getOutgoingSignal()!!.toLong())
    }

    @Test
    fun shouldResizeOnlyEnabledParallelBusesAndRestoreIndividualPins() = with(register) {
        combineDataBits = true
        assertTrue(!hasPort("I"))
        assertEquals("O", getDataOutput(0).name)
        parallelLoad = true
        for (count in ShiftRegister.STAGE_RANGE) {
            numberOfStages = count
            assertEquals(8, portsCount)
            assertEquals("I", getDataInput(0).name)
            assertEquals(count, getDataInput(0).bitWidth.width)
            assertEquals(count, getDataOutput(0).bitWidth.width)
        }
        parallelOutput = false
        assertTrue(!hasPort("O"))
        assertTrue(hasPort("I"))
        combineDataBits = false
        parallelOutput = true
        repeat(numberOfStages) {
            assertEquals("I$it", getDataInput(it).name)
            assertEquals("O$it", getDataOutput(it).name)
            assertEquals(1, getDataInput(it).bitWidth.width)
            assertEquals(1, getDataOutput(it).bitWidth.width)
        }
    }

    @Test
    fun shouldLimitStageCount() {
        assertEquals(4, ShiftRegister().numberOfStages)
        assertFailsWith<IllegalArgumentException> { ShiftRegister(1) }
        assertFailsWith<IllegalArgumentException> { register.numberOfStages = 17 }
        register.numberOfStages = 16
        assertEquals("O15", register.getDataOutput(15).name)
    }
}
