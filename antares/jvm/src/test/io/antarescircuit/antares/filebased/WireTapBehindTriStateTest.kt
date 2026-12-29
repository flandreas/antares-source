package io.antarescircuit.antares.filebased

import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.inout.DigitalCircuitInOutView
import io.antarescircuit.antares.view.input.SwitchView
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
    private lateinit var switchView: SwitchView

    private val wideValue = DigitalSignalFactory.of(BitWidth.BW_8, "E3")
    private val narrowValue = DigitalSignalFactory.of(BitWidth.BW_4, 6)

    @BeforeTest
    fun openAndStartCircuit() {
        openCircuit(UUID("391da646-488e-4369-bccf-0e03e1af52fa"))

        i1View = openedCircuitView.getWithId(1) as DigitalCircuitInOutView
        i2View = openedCircuitView.getWithId(6) as DigitalCircuitInOutView
        switchView = openedCircuitView.getWithId(9) as SwitchView
        probeView = openedCircuitView.getWithId(14) as ProbeView
        wireTapView = openedCircuitView.getWithId(16) as WireTapView

        startSimulation()
        processUntilQueueIsEmpty()

        i1View.model.setIncomingSignal(wideValue, scheduler)
        processUntilQueueIsEmpty()
    }

    @Test
    fun shouldKeepBusStableWhenDisabledInputChanges() {
        assertEquals(wideValue, probeView.model.signal)

        i2View.model.setIncomingSignal(narrowValue, scheduler)
        processUntilQueueIsEmpty()

        assertEquals(wideValue, probeView.model.signal)
    }

    @Test
    fun shouldHandOverBusWhenBothTriStateGatesSwitchInTheSameStep() {
        i2View.model.setIncomingSignal(narrowValue, scheduler)
        processUntilQueueIsEmpty()
        assertEquals(wideValue, probeView.model.signal)

        // TriState 2 drives only the low nibble through the tap.
        switchView.model.toggle(scheduler)
        processUntilQueueIsEmpty()
        val tappedValue = DigitalSignalFactory.undefined(BitWidth.BW_8).defineSubword(narrowValue, 0)
        assertEquals(tappedValue, probeView.model.signal)

        // TriState 1 takes over as TriState 2 releases the narrow side.
        switchView.model.toggle(scheduler)
        processUntilQueueIsEmpty()
        assertEquals(wideValue, probeView.model.signal)
        assertEquals(wideValue.getSubword(BitWidth.BW_4, 0), wireTapView.model.narrowSidePorts.single().net!!.signal)
    }
}
