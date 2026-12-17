package io.antarescircuit.antares.view.gate

import io.antarescircuit.antares.AbstractCircuitTest
import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.input.SwitchView
import io.antarescircuit.jabbah.draw.DrawableAdapter
import io.antarescircuit.jabbah.draw.DrawableEvent
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests which simulation events make a [LogicGateView] repaint. */
class LogicGateViewRepaintTest : AbstractCircuitTest() {

	private lateinit var circuitView: GraphView
	private lateinit var switchView: SwitchView
	private lateinit var gateView: LogicGateView

	override fun getCircuitView(): GraphView = circuitView

	@BeforeTest
	override fun setup() {
		super.setup()
		val builder = TestCircuitBuilder("test", styleProvider, eventBus)
		switchView = builder.addVerticeView(SwitchView())
		gateView = builder.addVerticeView(LogicGateView.notGateView())
		builder.connect(switchView, gateView)
		circuitView = builder.build()
	}

	@Test
	fun shouldNotRepaintOnSignalChangesWhenNetStateIsHidden() {
		assertEquals(0, countGateInvalidationsWhenToggling(speed = 100))
	}

	@Test
	fun shouldRepaintOnSignalChangesWhenNetStateIsShown() {
		assertTrue(countGateInvalidationsWhenToggling(speed = 50) > 0)
	}

	private fun countGateInvalidationsWhenToggling(speed: Int): Int {
		scheduler.systemSpeedCategory.systemSpeed.speed = speed
		startSimulation(1100L)
		proceedUntilQueueIsEmpty()
		var invalidations = 0
		gateView.addDrawableListener(object : DrawableAdapter() {
			override fun drawableInvalidated(event: DrawableEvent) {
				invalidations++
			}
		})
		switchView.model.toggle(scheduler)
		proceedUntilQueueIsEmpty()
		assertEquals(DigitalSignalFactory.of(false), gateView.model.getOutput<DigitalSignal>().getOutgoingSignal())
		return invalidations
	}
}
