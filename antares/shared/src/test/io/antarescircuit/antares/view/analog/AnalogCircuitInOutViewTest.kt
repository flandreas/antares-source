package io.antarescircuit.antares.view.analog

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.analog.AnalogCircuitInOut
import io.antarescircuit.antares.model.analog.AnalogGraph
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.time.ControlledTimeService
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.scheduler.Scheduler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.execution.scheduler.SchedulerTask
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnalogCircuitInOutViewTest {

	@BeforeTest
	fun setup() {
		AntaresTestRule.configure()
	}

	@Test
	fun shouldScheduleAnalogRecalculationAndUpdateVoltageLabelAtHighSpeed() {
		val eventBus = EventBusImpl()
		val speed = SystemSpeed(speed = SystemSpeed.MAX_SPEED, eventBus = eventBus)
		val speedCategory = CurrentSystemSpeedCategory(speed, eventBus)
		val timeService = ControlledTimeService()
		val noopTask = object : SchedulerTask {
			override val nameKey: String = "noop"
			override fun bind(scheduler: Scheduler) {}
			override fun startIfNeeded() {}
			override fun stop() {}
			override fun dispose() {}
		}
		val scheduler = SchedulerImpl(
			currentSystemSpeedCategory = speedCategory,
			task = noopTask,
			eventBus = eventBus,
			timeService = timeService
		)
		val graph = AnalogGraph()
		val graphView = AnalogGraphView(graph = graph)
		val inputModel = AnalogCircuitInOut(name = "IN")
		val inputView = AnalogCircuitInOutView(model = inputModel, eventBus = eventBus)
		graphView.add(inputView)

		try {
			scheduler.isActive = true
			assertTrue(scheduler.isStateHidden, "Max speed should run with isStateHidden = true")

			graphView.executionStart(scheduler)
			timeService.setTimeMillis(1_000L)
			scheduler.proceedTo(1_000_000_000L)
			assertEquals("0.0 V", inputView.voltageLabel.text)

			inputModel.toggle(scheduler)
			assertEquals(5.0, inputModel.signal?.voltage)

			timeService.setTimeMillis(2_000L)
			var steps = 0
			var scheduledReanalyze = false
			while (!scheduler.isQueueEmpty && steps < 20) {
				if (scheduler.nextScheduledActors().any { it !== inputModel }) {
					scheduledReanalyze = true
				}
				scheduler.execute()
				steps++
			}

			assertTrue(scheduledReanalyze, "Toggling AnalogCircuitInOut at high speed must trigger AnalogGraphView.recalculate via REQUEST_REANALYZE")
			assertEquals("5.0 V", inputView.voltageLabel.text)
		} finally {
			graphView.executionStop(scheduler)
			graphView.dispose()
		}
	}
}
