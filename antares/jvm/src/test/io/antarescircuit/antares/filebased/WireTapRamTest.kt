package io.antarescircuit.antares.filebased

import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.input.SwitchView
import io.antarescircuit.antares.view.net.ProbeView
import io.antarescircuit.jabbah.base.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WireTapRamTest : AbstractFileBasedTest() {

    @Test
    fun shouldDriveFullByteWhenProgramCounterReleasesLowNibble() {
        openCircuit(UUID("1d443cea-64f1-4851-b929-6c4af19c09e9"))
        val ram = (openedCircuitView.getWithId(1) as AsynchronousRAMView).model
        val probe = (openedCircuitView.getWithId(4) as ProbeView).model
        val switch = (openedCircuitView.getWithId(12) as SwitchView).model

        startSimulation()
        ram.write(0, 0xE3UL)
        processUntilQueueIsEmpty()
        val zero = DigitalSignalFactory.of(BitWidth.BW_4, 0)
        val pcValue = DigitalSignalFactory.undefined(BitWidth.BW_8).defineSubword(zero, 0)
        assertEquals(pcValue, probe.signal)

        switch.toggle(scheduler)
        processUntilQueueIsEmpty()
        assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, "E3"), probe.signal)
        assertNull(ram.getDataPort().net!!.executionError)

        switch.toggle(scheduler)
        processUntilQueueIsEmpty()
        assertEquals(pcValue, probe.signal)

        // Only the untapped bits change when both drivers supply the same low nibble.
        ram.write(0, 0xE0UL)
        switch.toggle(scheduler)
        processUntilQueueIsEmpty()
        assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, "E0"), probe.signal)
        assertNull(ram.getDataPort().net!!.executionError)
    }
}
