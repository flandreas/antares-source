package io.antarescircuit.antares.view

import io.antarescircuit.antares.AbstractCircuitTest
import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.view.gate.LogicGateView
import io.antarescircuit.antares.view.input.SwitchView
import io.antarescircuit.antares.view.net.ProbeView
import io.antarescircuit.jabbah.draw.DrawableAdapter
import io.antarescircuit.jabbah.draw.DrawableEvent
import io.antarescircuit.jabbah.graph.model.GraphElementAdapter
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.jabbah.graph.model.IgnoredSimulationEvents
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests that graph elements skip only the simulation events that all their listeners ignore. */
class IgnoredSimulationEventsTest : AbstractCircuitTest() {

	private lateinit var circuitView: GraphView
	private lateinit var switchView: SwitchView
	private lateinit var gateView: LogicGateView
	private lateinit var probeView: ProbeView

	override fun getCircuitView(): GraphView = circuitView

	@BeforeTest
	override fun setup() {
		super.setup()
		val builder = TestCircuitBuilder("test", styleProvider, eventBus)
		switchView = builder.addVerticeView(SwitchView())
		gateView = builder.addVerticeView(LogicGateView.notGateView())
		probeView = builder.addVerticeView(ProbeView())
		builder.connect(switchView, gateView)
		builder.connect(gateView, probeView)
		circuitView = builder.build()
	}

	@Test
	fun shouldSkipSimulationEventsThatAllListenersIgnoreWhenNetStateIsHidden() {
		assertEquals(0, countGateEventsWhenToggling(speed = 100, IgnoredSimulationEvents.ALL))
	}

	@Test
	fun shouldSendSimulationEventsWhenNetStateIsShown() {
		assertTrue(countGateEventsWhenToggling(speed = 50, IgnoredSimulationEvents.ALL) > 0)
	}

	@Test
	fun shouldSendSimulationEventsToListenerThatIgnoresNone() {
		assertTrue(countGateEventsWhenToggling(speed = 100, IgnoredSimulationEvents.NONE) > 0)
	}

	@Test
	fun shouldUpdateProbeWhenNetStateIsHidden() {
		scheduler.systemSpeedCategory.systemSpeed.speed = 100
		startSimulation(1100L)
		proceedUntilQueueIsEmpty()
		var invalidations = 0
		probeView.addDrawableListener(object : DrawableAdapter() {
			override fun drawableInvalidated(event: DrawableEvent) {
				invalidations++
			}
		})

		switchView.model.toggle(scheduler)
		proceedUntilQueueIsEmpty()

		assertTrue(invalidations > 0)
	}

	private fun countGateEventsWhenToggling(speed: Int, ignored: Int): Int {
		scheduler.systemSpeedCategory.systemSpeed.speed = speed
		startSimulation(1100L)
		proceedUntilQueueIsEmpty()
		var events = 0
		gateView.model.addGraphElementListener(object : GraphElementAdapter() {
			override fun stateChanged(e: GraphElementEvent) {
				if (e.signalHandler != null) events++
			}

			override val ignoredSimulationEvents: Int get() = ignored
		})

		switchView.model.toggle(scheduler)
		proceedUntilQueueIsEmpty()

		return events
	}
}
