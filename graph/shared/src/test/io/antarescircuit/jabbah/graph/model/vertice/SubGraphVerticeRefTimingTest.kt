package io.antarescircuit.jabbah.graph.model.vertice

import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.base.time.TimeService
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.execution.scheduler.SchedulerTask
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.TestLibraryBuilder
import io.antarescircuit.jabbah.graph.library.LibraryImpl
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.MemoryLibraryPersistenceService
import io.antarescircuit.jabbah.graph.model.GenericGraphType
import io.antarescircuit.jabbah.graph.model.GraphExecutionContext
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubGraphVerticeRefTimingTest {

	@BeforeTest
	fun setup() {
		GraphViewTestRule.configure()
		LibraryModule.userLibraryPersistenceService = MemoryLibraryPersistenceService()
		LibraryModule.libraryHolder.l = LibraryImpl(TranslatableText("test"))
	}

	@Test
	fun shouldPreserveSubGraphPropagationDelayDuringInteractiveHighSpeedExecution() {
		val library = LibraryModule.libraryHolder.library
		val metaGraph = TestLibraryBuilder().addInnerCustomComponent(library)
		val subGraphRef = SubGraphVerticeRef.fromSubGraphVertice(
			GenericGraphType,
			metaGraph.containerDrawing.createSubGraphVertice(),
			LibraryModule.libraryHolder
		)
		subGraphRef.propagationDelay = LongValueImpl(500L)

		val eventBus = EventBusImpl()
		val speed = SystemSpeed(speed = SystemSpeed.MAX_SPEED, eventBus = eventBus)
		val speedCategory = CurrentSystemSpeedCategory(speed, eventBus)
		// Non-ControlledTimeService (interactive run) with fast clock so slots execute immediately
		var now = 0L
		val interactiveTimeService = object : TimeService {
			override fun nowNanos(): Long {
				now += 1_000_000L
				return now
			}
			override fun nowMillis(): Long = now / 1_000_000L
		}
		val noopTask = object : SchedulerTask {
			override val nameKey: String = "noop"
			override fun bind(scheduler: io.antarescircuit.jabbah.execution.scheduler.Scheduler) {}
			override fun startIfNeeded() {}
			override fun stop() {}
			override fun dispose() {}
		}
		val scheduler = SchedulerImpl(
			currentSystemSpeedCategory = speedCategory,
			task = noopTask,
			isDeepExecution = true,
			eventBus = eventBus,
			timeService = interactiveTimeService
		)
		scheduler.executionContext = GraphExecutionContext<Any>()
		scheduler.isActive = true
		assertTrue(scheduler.isStateHidden, "Interactive max-speed run should have isStateHidden = true")

		var afterInitTime = -1L
		scheduler.afterInitialization { afterInitTime = scheduler.executionTime }

		subGraphRef.executionInitialize(scheduler)
		subGraphRef.executionStart(scheduler)
		val inputPort = subGraphRef.getInput<Any>("I")
		inputPort.setIncomingSignal("hello", scheduler)

		while (!scheduler.isQueueEmpty) {
			scheduler.execute()
		}

		assertEquals(500L, afterInitTime, "SubGraphVerticeRef propagation delay must not be skipped during interactive high-speed runs")
	}
}
