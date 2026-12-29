package io.antarescircuit.antares.filebased

import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.inout.DigitalCircuitInOutView
import io.antarescircuit.antares.view.net.ProbeView
import io.antarescircuit.antares.view.net.WireTapView
import io.antarescircuit.jabbah.base.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WireTapBehindTriStateTest : AbstractFileBasedTest() {

    private lateinit var i1View: DigitalCircuitInOutView
    private lateinit var i2View: DigitalCircuitInOutView
    private lateinit var probeView: ProbeView
    private lateinit var wireTapView: WireTapView

    @BeforeTest
    fun openAndStartCircuit() {
        openCircuit(UUID("391da646-488e-4369-bccf-0e03e1af52fa"))

        i1View = openedCircuitView.getWithId(1) as DigitalCircuitInOutView
        i2View = openedCircuitView.getWithId(6) as DigitalCircuitInOutView
        probeView = openedCircuitView.getWithId(14) as ProbeView
        wireTapView = openedCircuitView.getWithId(16) as WireTapView

        startSimulation()
        processUntilQueueIsEmpty()
    }

    @Test
    fun shouldNotPropagateUndefined() {
        i1View.model.setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, "E3"), scheduler)
        processUntilQueueIsEmpty()
        assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, "E3"), probeView.model.signal)

        // Enter 6. Since TriState 2 is disabled, this must not change the value on the bus.
        // Before the change in this commit, the bus got the wrong value "Z3"
        i2View.model.setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_4, 6), scheduler)
        processUntilQueueIsEmpty()
        assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, "E3"), probeView.model.signal)
    }
}