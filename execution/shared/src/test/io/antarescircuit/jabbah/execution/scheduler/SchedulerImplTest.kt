package io.antarescircuit.jabbah.execution.scheduler

import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.LongValue
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.math.MILLION
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.time.ControlledTimeService
import io.antarescircuit.jabbah.base.time.ControlledTimer
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.base.time.TimeService
import io.antarescircuit.jabbah.execution.ExecutionError
import io.antarescircuit.jabbah.execution.ExecutionTestRule
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.*
import io.antarescircuit.jabbah.execution.noise.NoNoiseGenerator
import io.antarescircuit.jabbah.execution.noise.NoiseGeneratorHolder
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import dev.mokkery.*
import dev.mokkery.answering.returns
import dev.mokkery.matcher.any
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlin.test.*

class SchedulerImplTest {

	private val timeService: ControlledTimeService
	private val eventBus = EventBusImpl()
	private val scheduler: SchedulerImpl
	private var breakpointEvent: BreakpointEvent? = null

	init {
		ExecutionTestRule.configure()
		val currentSystemSpeedCategory = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.MAX_SPEED, eventBus = eventBus), eventBus)
		timeService = ControlledTimeService()
		scheduler = SchedulerImpl(
			currentSystemSpeedCategory,
			timeService,
			eventBus,
			NoiseGeneratorHolder(NoNoiseGenerator(), eventBus),
			task = TimedSchedulerTask(currentSystemSpeedCategory, ControlledTimer(timeService))
		)
		eventBus.register(BreakpointEvent::class) { breakpointEvent = it }
	}

	/** ---- Basics tests */

	@Test
	fun shouldArmAtDeadlineBeforeAnyActorAtTheSameTime() {
		val manual = createManualScheduler()
		val phases = mutableListOf<Boolean>()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				phases.add(signalHandler.isInitializing)
				signalHandler.actingDone(this, data)
			}
		}
		var releasedAt: Long? = null
		manual.isActive = true
		manual.requestActingAfter(actor, 150, createActorData())
		manual.initializationDeadline = 150
		manual.afterInitialization { releasedAt = manual.executionTime }

		manual.execute()
		assertEquals(150L, manual.executionTime)
		assertEquals(150L, releasedAt)
		assertFalse(manual.isInitializing)
		assertTrue(phases.isEmpty())
		manual.execute()
		assertEquals(listOf(false), phases)
		manual.dispose()
	}

	@Test
	fun shouldProcessDeadlineWithoutWaitingForTheNextActor() {
		val manual = createManualScheduler()
		var acted = false
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				acted = true
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		manual.initializationDeadline = 150
		manual.requestActingAfter(actor, 2_000, createActorData())

		manual.execute()
		assertEquals(150L, manual.executionTime)
		assertFalse(manual.isInitializing)
		assertFalse(acted)
		manual.execute()
		assertEquals(2_000L, manual.executionTime)
		assertTrue(acted)
		manual.dispose()
	}

	@Test
	fun shouldRespectDeadlineInTimedExecution() {
		val manual = createManualScheduler().apply { isSingleStepMode = false }
		manual.isActive = true
		manual.initializationDeadline = 150
		manual.requestActingAfter(createActor(isBreakpoint = false), 2_000, createActorData())
		timeService.setTimeNanos(149)
		manual.execute()
		assertTrue(manual.isInitializing)
		assertEquals(149L, manual.executionTime)
		timeService.setTimeNanos(500)
		manual.execute()
		assertFalse(manual.isInitializing)
		assertEquals(150L, manual.executionTime)
		manual.dispose()
	}

	@Test
	fun shouldFinishInitializationWhenNothingWasRequestedAtStart() {
		val manual = createManualScheduler()
		manual.isActive = true
		var released = false
		manual.afterInitialization { released = true }

		manual.startDone()
		assertTrue(released)
		assertFalse(manual.isInitializing)
		manual.dispose()
	}

	@Test
	fun shouldFinishBeforeDeadlineWhenPropagationSettles() {
		val manual = createManualScheduler()
		manual.isActive = true
		manual.initializationDeadline = 150
		var releasedAt: Long? = null
		manual.afterInitialization { releasedAt = manual.executionTime }
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				signalHandler.actingDone(this, data)
			}
		}
		manual.requestActingAfter(actor, 5, createActorData())

		manual.execute()
		assertEquals(5L, releasedAt)
		assertFalse(manual.isInitializing)
		assertTrue(manual.isQueueEmpty)
		manual.isActive = false
		assertNull(manual.initializationDeadline)
		manual.isActive = true
		assertNull(manual.initializationDeadline)
		manual.dispose()
	}

	@Test
	fun shouldAllowAdvancingTimeFeedbackUntilAnExplicitDeadline() {
		val manual = createManualScheduler()
		val issues = mutableListOf<IssueImpl>()
		eventBus.register(IssueImpl::class) { issues.add(it) }
		val feedback = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				signalHandler.actingDone(this, data)
				signalHandler.requestActingAfter(this, 1, data)
			}
		}
		val deadline = SchedulerImpl.INITIALIZATION_WAVE_LIMIT + 250L
		manual.isActive = true
		manual.initializationDeadline = deadline
		manual.requestActingAfter(feedback, 1, createActorData())
		repeat(SchedulerImpl.INITIALIZATION_WAVE_LIMIT + 200) { manual.execute() }
		assertTrue(manual.isInitializing)
		assertTrue(issues.isEmpty())
		repeat(50) { manual.execute() }
		assertEquals(deadline, manual.executionTime)
		assertFalse(manual.isInitializing)
		assertTrue(issues.isEmpty())
		manual.dispose()
	}

	@Test
	fun shouldSettleInitialPropagationBeforeStartingSources() {
		val manual = createManualScheduler()
		val phases = mutableListOf<Boolean>()
		val source = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				phases.add(signalHandler.isInitializing)
				signalHandler.actingDone(this, data)
			}
		}
		val last = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				phases.add(signalHandler.isInitializing)
				signalHandler.actingDone(this, data)
			}
		}
		val first = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				phases.add(signalHandler.isInitializing)
				signalHandler.actingDone(this, data)
				// The queue is briefly empty inside this act(), before the next wave is requested.
				signalHandler.requestActingAfter(last, 10, data)
			}
		}
		manual.isActive = true
		manual.afterInitialization { manual.requestActingAfter(source, 7, createActorData()) }
		manual.requestActingAfter(first, 5, createActorData())

		manual.execute()
		assertTrue(manual.isInitializing)
		manual.execute()
		assertFalse(manual.isInitializing)
		assertEquals(15L, manual.executionTime)
		manual.execute()
		assertEquals(22L, manual.executionTime)
		assertEquals(listOf(true, true, false), phases)
		assertTrue(manual.isQueueEmpty)
		manual.dispose()
	}

	@Test
	fun shouldWaitForVisualizationBeforeCompletingInitialization() {
		val manual = createManualScheduler()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) { }
		}
		var started = false
		manual.isActive = true
		manual.afterInitialization { started = true }
		manual.requestActingAfter(actor, 0, createActorData())

		manual.execute()
		assertTrue(manual.isInitializing)
		assertFalse(started)
		manual.actingDone(actor, null)
		assertFalse(manual.isInitializing)
		assertTrue(started)
		manual.dispose()
	}

	@Test
	fun shouldDiscardDeferredSourcesWhenStoppedAndInitializeAgainOnRestart() {
		val manual = createManualScheduler()
		var oldSourceStarted = false
		var newSourceStarted = false
		manual.isActive = true
		manual.afterInitialization { oldSourceStarted = true }
		manual.isActive = false
		assertFalse(manual.isInitializing)
		manual.isActive = true
		manual.afterInitialization { newSourceStarted = true }
		manual.execute()

		assertFalse(oldSourceStarted)
		assertTrue(newSourceStarted)
		assertFalse(manual.isInitializing)
		manual.dispose()
	}

	@Test
	fun shouldReportInitializationThatNeverSettlesWithoutStartingSources() {
		val manual = createManualScheduler()
		val issues = mutableListOf<IssueImpl>()
		eventBus.register(IssueImpl::class) { issues.add(it) }
		var sourceStarted = false
		val feedback = object : ActorImpl(id = 42) {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				signalHandler.actingDone(this, data)
				signalHandler.requestActingAfter(this, 1, data)
			}
		}
		manual.isActive = true
		manual.isStopOnIssue = false
		manual.afterInitialization { sourceStarted = true }
		manual.requestActingAfter(feedback, 1, createActorData())

		repeat(SchedulerImpl.INITIALIZATION_WAVE_LIMIT + 200) { manual.execute() }

		assertEquals(1, issues.size)
		assertTrue(issues.single().origin.contains("(42)"))
		assertTrue(manual.isInitializing)
		assertFalse(sourceStarted)
		manual.dispose()
	}

	@Test
	fun shouldStopTaskAndUnregisterAllHandlersWhenDisposed() {
		val bus = EventBusImpl()
		val speed = CurrentSystemSpeedCategory(SystemSpeed(eventBus = bus), bus)
		val noise = NoiseGeneratorHolder(NoNoiseGenerator(), bus)
		val registeredBefore = bus.size
		val timer = ControlledTimer(timeService)
		val disposable = SchedulerImpl(speed, timeService, bus, noise, task = TimedSchedulerTask(speed, timer, bus))
		disposable.isActive = true
		disposable.requestActingAfter(createActor(), 100 * MILLION, createActorData())
		assertTrue(timer.isRunning())

		disposable.dispose()
		disposable.dispose()

		assertFalse(timer.isRunning())
		assertEquals(registeredBefore, bus.size)
	}

	@Test
	fun shouldIgnoreLateRequestsWhenDisposed() {
		val bus = EventBusImpl()
		val speed = CurrentSystemSpeedCategory(SystemSpeed(eventBus = bus), bus)
		val timer = ControlledTimer(timeService)
		val disposable = SchedulerImpl(speed, timeService, bus, NoiseGeneratorHolder(NoNoiseGenerator(), bus), task = TimedSchedulerTask(speed, timer, bus))
		disposable.isActive = true
		disposable.dispose()

		// E.g. a signal animation finishing after its viewer has been closed
		disposable.requestActingAfter(createActor(), 100 * MILLION, createActorData())

		assertFalse(disposable.isActive)
		assertFalse(timer.isRunning())
	}

	@Test
	fun shouldActAfterDelay() {
		val actor = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())

		timeService.setTimeMillis(150)

		verify { actor.act(any(), any()) }
	}

	@Test
	fun shouldNotActBeforeDelay() {
		val actor = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 200 * MILLION, createActorData())

		timeService.setTimeMillis(150)

		verify(exactly(0)) { actor.act(any(), any()) }
	}

	@Test
	fun shouldActAllWithSameDelay() {
		val actor1 = createActor()
		val actor2 = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor1, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(actor2, 100 * MILLION, createActorData())

		timeService.setTimeMillis(150)

		verify(exactly(1)) { actor1.act(any(), any()) }
		verify(exactly(1)) { actor2.act(any(), any()) }
	}

	@Test
	fun shouldForgetAfterActing() {
		val actor = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())
		timeService.setTimeMillis(300)

		scheduler.actingDone(actor, createActorData())

		verify(exactly(1)) { actor.act(any(), any()) }
		assertEquals(0, scheduler.numberOfRemainingSlots)
	}

	@Test
	fun shouldActOnlyOnceWhenRequestedTwice() {
		val actor = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())

		timeService.setTimeMillis(150)

		verify(exactly(1)) { actor.act(any(), any()) }
	}

	/** ---- Stepping tests */

	@Test
	fun shouldWaitInBreakpoint() {
		val actor = createActor()
		scheduler.isSoftBreakpointsEnabled = true
		scheduler.isSingleStepMode = true
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())

		timeService.setTimeMillis(150)

		verify(exactly(0)) { actor.act(any(), any()) }
		assertTrue(scheduler.isInBreakpoint)
		assertNotNull(breakpointEvent)
	}

	@Test
	fun shouldResumeFromBreakpoint() {
		val actor1 = createActor()
		val actor2 = createActor()
		scheduler.isSoftBreakpointsEnabled = true
		scheduler.isActive = true
		scheduler.isSingleStepMode = true
		scheduler.requestActingAfter(actor1, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(actor2, 200 * MILLION, createActorData())

		timeService.setTimeMillis(150)
		scheduler.systemSpeedCategory.systemSpeed.resume()
		verify(exactly(1)) { actor1.act(any(), any()) }
		verify(exactly(0)) { actor2.act(any(), any()) }

		timeService.setTimeMillis(250)
		scheduler.systemSpeedCategory.systemSpeed.resume()
		verify(exactly(0)) { actor1.act(any(), any()) }
	}

	@Test
	fun shouldNotWaitForRealTimeWhenResuming() {
		val actor1 = createActor()
		val actor2 = createActor()
		scheduler.isSoftBreakpointsEnabled = true
		scheduler.isActive = true
		scheduler.isSingleStepMode = true
		scheduler.requestActingAfter(actor1, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(actor2, 200 * MILLION, createActorData())

		timeService.setTimeMillis(50)
		scheduler.systemSpeedCategory.systemSpeed.resume()
		verify(exactly(1)) { actor1.act(any(), any()) }
		verify(exactly(0)) { actor2.act(any(), any()) }

		timeService.setTimeMillis(80)
		scheduler.systemSpeedCategory.systemSpeed.resume()
		verify(exactly(0)) { actor1.act(any(), any()) }
	}

	@Test
	fun shouldContinueFromSimulationTimeAfterSpeedCategoryChange() {
		val manual = createManualScheduler().apply { isSingleStepMode = false }
		val actor = createActor(isBreakpoint = false)
		manual.isActive = true
		manual.requestActingAfter(actor, 100 * MILLION, createActorData())
		// The simulation fell behind real time, e.g. while animating at a slow speed
		timeService.setTimeMillis(1_000)

		manual.systemSpeedCategory.systemSpeed.speed = 10
		manual.execute()
		verify(exactly(0)) { actor.act(any(), any()) }

		timeService.setTimeMillis(1_100)
		manual.execute()
		verify(exactly(1)) { actor.act(any(), any()) }
		manual.dispose()
	}

	@Test
	fun shouldEndSingleStepBeforeStepBreakpointActor() {
		var otherActed = 0
		val other = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				otherActed++
				signalHandler.actingDone(this, data)
			}
		}
		val clock = createActor()
		scheduler.isSoftBreakpointsEnabled = false
		scheduler.stepBreakpoint = { it === clock }
		scheduler.isSingleStepMode = true
		scheduler.isActive = true
		scheduler.requestActingAfter(other, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(clock, 200 * MILLION, createActorData())

		timeService.setTimeMillis(150)

		assertEquals(1, otherActed)
		verify(exactly(0)) { clock.act(any(), any()) }
		assertTrue(scheduler.isInBreakpoint)
	}

	/** A step started after a plain pause consults [SchedulerImpl.stepBreakpoint] also for the slot it starts with. */
	@Test
	fun shouldConsultStepBreakpointForFirstSlotAfterPause() {
		val consulted = mutableListOf<Actor>()
		val first = createActor(isBreakpoint = false)
		val second = createActor(isBreakpoint = false)
		scheduler.isSoftBreakpointsEnabled = false
		scheduler.stepBreakpoint = { consulted.add(it); it === second }
		scheduler.isActive = true
		scheduler.systemSpeedCategory.systemSpeed.pause()
		scheduler.requestActingAfter(first, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(second, 200 * MILLION, createActorData())

		scheduler.isSingleStepMode = true
		scheduler.systemSpeedCategory.systemSpeed.resume()

		assertEquals(listOf(first), consulted.take(1))
		verify(exactly(1)) { first.act(any(), any()) }
	}

	@Test
	fun shouldPause() {
		val actor = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())

		scheduler.systemSpeedCategory.systemSpeed.pause()
		timeService.setTimeMillis(150)

		verify(exactly(0)) { actor.act(any(), any()) }
	}

	@Test
	fun shouldResume() {
		val actor = createActor()
		scheduler.isActive = true
		scheduler.requestActingAfter(actor, 100 * MILLION, createActorData())

		scheduler.systemSpeedCategory.systemSpeed.pause()
		timeService.setTimeMillis(150)
		verify(exactly(0)) { actor.act(any(), any()) }

		scheduler.systemSpeedCategory.systemSpeed.resume()
		timeService.setTimeMillis(250)
		verify(exactly(1)) { actor.act(any(), any()) }
	}

	/** ---- Animation tests */

	@Test
	fun shouldWaitForActingDone() {
		val actor1: Actor = mock(MockMode.autofill)
		val actor2 = createActor()

		scheduler.isActive = true
		scheduler.requestActingAfter(actor1, 100 * MILLION, createActorData())

		timeService.setTimeMillis(150)
		verify(exactly(1)) { actor1.act(any(), any()) }
		verify(exactly(0)) { actor2.act(any(), any()) }

		resetCalls()
		timeService.setTimeMillis(300)
		verify(exactly(0)) { actor1.act(any(), any()) }
		verify(exactly(0)) { actor2.act(any(), any()) }
	}

	@Test
	fun shouldProcessActingDone() {
		val actor1 = createActor()
		val actor2 = ForwardingActor(actor1)

		scheduler.isActive = true
		scheduler.requestActingAfter(actor2, 100 * MILLION, createActorData())

		timeService.setTimeMillis(150)
		assertTrue(actor2.actingCalled)
		verify(exactly(0)) { actor1.act(any(), any()) }
		assertEquals(1, scheduler.numberOfRemainingSlots)

		scheduler.actingDone(actor2, createActorData())
		assertEquals(1, scheduler.numberOfRemainingSlots)

		timeService.setTimeMillis(250)
		verify(exactly(1)) { actor1.act(any(), any()) }
		scheduler.actingDone(actor1, createActorData())
		assertEquals(0, scheduler.numberOfRemainingSlots)
	}

	@Test
	fun shouldAnimateInParallel() {
		val actor1 = createActor()
		val actor2 = ForwardingActor(actor1)
		val actor3 = ForwardingActor(actor1)

		scheduler.isActive = true
		scheduler.requestActingAfter(actor2, 100 * MILLION, createActorData())
		scheduler.requestActingAfter(actor3, 100 * MILLION, createActorData())
		assertEquals(1, scheduler.numberOfRemainingSlots)

		timeService.setTimeMillis(150)
		verify(exactly(0)) { actor1.act(any(), any()) }
		assertTrue(actor2.actingCalled)
		assertTrue(actor3.actingCalled)

		scheduler.actingDone(actor2, createActorData())
		scheduler.actingDone(actor3, createActorData())
		assertEquals(1, scheduler.numberOfRemainingSlots)

		timeService.setTimeMillis(300)
		verify(exactly(1)) { actor1.act(any(), any()) }
	}

	@Test
	fun shouldActPrematurely() {
		val actor = createActor(propagationDelay = 100 * MILLION )
		val actorData = createActorData()

		scheduler.isActive = true
		scheduler.requestActingAfter(actor, actor.propagationDelay.value, actorData)
		timeService.setTimeMillis(50)

		scheduler.actPrematurely(actor, actorData)
		verify { actor.act(any(), any())}
	}

	@Test
	fun shouldExecuteManyPendingTimesInOrderAndCoalesceLatestData() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		val expected = List(200) { createActorData() }
		for (i in expected.indices.reversed()) {
			manual.requestActingAfter(actor, (i + 1).toLong(), createActorData())
			manual.requestActingAfter(actor, (i + 1).toLong(), expected[i])
		}
		assertEquals(expected.size, manual.numberOfRemainingSlots)
		repeat(expected.size) { manual.execute() }
		assertEquals(expected, calls)
		assertTrue(manual.isQueueEmpty)
		manual.dispose()
	}

	@Test
	fun shouldKeepNewSlotScheduledAtSameTimeAfterSynchronousCompletion() {
		val manual = createManualScheduler()
		val calls = mutableListOf<String>()
		val target = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add("target")
				signalHandler.actingDone(this, data)
			}
		}
		val source = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add("source")
				signalHandler.actingDone(this, data)
				signalHandler.requestActingAfter(target, 0, data)
			}
		}
		manual.isActive = true
		manual.requestActingAfter(source, 10, createActorData())
		manual.execute()
		assertEquals(1, manual.numberOfRemainingSlots)
		manual.execute()
		assertEquals(listOf("source", "target"), calls)
		assertTrue(manual.isQueueEmpty)
		manual.dispose()
	}

	@Test
	fun shouldRemovePrematureSlotsAndForgetSlotsOnRestart() {
		val manual = createManualScheduler()
		var calls = 0
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls++
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		manual.requestActingAfter(createActor(), 10, createActorData())
		manual.requestActingAfter(actor, 20, createActorData())
		manual.actPrematurely(actor, null)
		assertEquals(1, manual.numberOfRemainingSlots)
		manual.requestActingAfter(actor, 20, createActorData())
		assertEquals(2, manual.numberOfRemainingSlots)
		manual.isActive = false
		manual.isActive = true
		manual.requestActingAfter(actor, 20, createActorData())
		assertEquals(1, manual.numberOfRemainingSlots)
		manual.execute()
		assertEquals(2, calls)
		assertTrue(manual.isQueueEmpty)
		manual.dispose()
	}

	@Test
	fun shouldWaitWhenNonMonotonicClockStepsBackward() {
		var nowMs = 0L
		val nonMonotonicTimeService = object : TimeService {
			override fun nowMillis(): Long = nowMs
			override fun nowNanos(): Long = nowMs * MILLION
		}
		val localSpeed = CurrentSystemSpeedCategory(SystemSpeed(SystemSpeed.MAX_SPEED, eventBus), eventBus)
		val nonMonotonicScheduler = SchedulerImpl(
			localSpeed,
			nonMonotonicTimeService,
			eventBus,
			NoiseGeneratorHolder(NoNoiseGenerator()),
			ManualSchedulerTask()
		)
		val acted = mutableListOf<String>()
		val actor1 = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				acted.add("10ms@${signalHandler.executionTime}")
				signalHandler.actingDone(this, data)
			}
		}
		val actor2 = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				acted.add("20ms@${signalHandler.executionTime}")
				signalHandler.actingDone(this, data)
			}
		}

		nonMonotonicScheduler.isActive = true
		nonMonotonicScheduler.requestActingAfter(actor1, 10L * MILLION, createActorData())
		nonMonotonicScheduler.requestActingAfter(actor2, 20L * MILLION, createActorData())

		nowMs = 100L
		val first = nonMonotonicScheduler.execute()
		assertTrue(first.recalculated)
		assertEquals(listOf("10ms@${10L * MILLION}"), acted)

		// Clock jumps backward from 100ms to 12ms: 20ms slot must wait instead of running immediately.
		nowMs = 12L
		val second = nonMonotonicScheduler.execute()
		assertFalse(second.recalculated)
		assertEquals(1, nonMonotonicScheduler.numberOfRemainingSlots)
		assertEquals(listOf("10ms@${10L * MILLION}"), acted)

		// Once clock reaches 20ms, the second slot executes.
		nowMs = 20L
		val third = nonMonotonicScheduler.execute()
		assertTrue(third.recalculated)
		assertEquals(listOf("10ms@${10L * MILLION}", "20ms@${20L * MILLION}"), acted)

		nonMonotonicScheduler.dispose()
		localSpeed.dispose()
	}

	@Test
	fun shouldNotLoseRequestMadeWhileActorIsStillActing() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val second = createActorData()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				// A zero-delay re-request while still acting, e.g. a changed input during a signal animation
				if (calls.size == 1) signalHandler.requestActingAfter(this, 0, second)
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		val first = createActorData()
		manual.requestActingAfter(actor, 10, first)

		while (!manual.isQueueEmpty) manual.execute()

		assertEquals(listOf(first, second), calls)
		manual.dispose()
	}

	@Test
	fun shouldActUponEachDataThatCannotBeReplaced() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		val a = KeyedActorData("a")
		val b = KeyedActorData("b")
		val laterB = KeyedActorData("b")
		val laterA = KeyedActorData("a")
		manual.requestActingAfter(actor, 10, a)
		manual.requestActingAfter(actor, 10, b)
		manual.requestActingAfter(actor, 10, laterB)
		manual.requestActingAfter(actor, 10, laterA)

		while (!manual.isQueueEmpty) manual.execute()

		assertEquals(listOf<ActorData>(a, laterB, laterA), calls)
		assertEquals(10L, manual.executionTime)
		manual.dispose()
	}

	@Test
	fun shouldReplaceDataOfSameKey() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		val later = KeyedActorData("a")
		manual.requestActingAfter(actor, 10, KeyedActorData("a"))
		manual.requestActingAfter(actor, 10, later)

		while (!manual.isQueueEmpty) manual.execute()

		assertEquals(listOf<ActorData>(later), calls)
		manual.dispose()
	}

	@Test
	fun shouldActUponEachDataThatCannotBeReplacedWhenRequestedWhileActing() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val first = KeyedActorData("first")
		val a = KeyedActorData("a")
		val b = KeyedActorData("b")
		val laterB = KeyedActorData("b")
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				if (data === first) {
					signalHandler.requestActingAfter(this, 0, a)
					signalHandler.requestActingAfter(this, 0, b)
					signalHandler.requestActingAfter(this, 0, laterB)
				}
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		manual.requestActingAfter(actor, 10, first)

		while (!manual.isQueueEmpty) manual.execute()

		assertEquals(listOf<ActorData>(first, a, laterB), calls)
		manual.dispose()
	}

	@Test
	fun shouldActUponPendingDataWhenActingPrematurely() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		val a = KeyedActorData("a")
		val b = KeyedActorData("b")
		manual.requestActingAfter(actor, 100, a)
		manual.requestActingAfter(actor, 100, b)

		manual.actPrematurely(actor, null)

		assertEquals(listOf<ActorData>(a, b), calls)
		assertTrue(manual.isQueueEmpty)
		manual.dispose()
	}

	@Test
	fun shouldIgnoreStaleActingDoneAfterRequestWasRearmed() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		// Acting completes asynchronously, like an animated net with two animations
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
			}
		}
		manual.isActive = true
		val first = createActorData()
		val second = createActorData()
		manual.requestActingAfter(actor, 10, first)
		manual.execute()
		manual.requestActingAfter(actor, 0, second)

		manual.actingDone(actor, first)
		manual.actingDone(actor, first)
		manual.execute()

		assertEquals(listOf(first, second), calls)
		manual.dispose()
	}

	@Test
	fun shouldCompleteActingRequestAndKeepLaterRequestOfSameActor() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		// Acting completes asynchronously, while the actor already has a request at a later time
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
			}
		}
		manual.isActive = true
		val first = createActorData()
		val later = createActorData()
		manual.requestActingAfter(actor, 20, later)
		manual.requestActingAfter(actor, 10, first)
		manual.execute()

		manual.actingDone(actor, first)
		assertEquals(1, manual.numberOfRemainingSlots)
		manual.execute()
		manual.actingDone(actor, later)

		assertEquals(listOf(first, later), calls)
		assertTrue(manual.isQueueEmpty)
		manual.dispose()
	}

	@Test
	fun shouldChainRequestsOfActorsThatDoNotExtendActorImpl() {
		val manual = createManualScheduler()
		val calls = mutableListOf<ActorData>()
		val actor = object : Actor by ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(data)
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		val first = createActorData()
		val later = createActorData()
		manual.requestActingAfter(actor, 20, later)
		manual.requestActingAfter(actor, 10, first)

		while (!manual.isQueueEmpty) manual.execute()

		assertEquals(listOf(first, later), calls)
		manual.dispose()
	}

	@Test
	fun shouldDetachPendingRequestsFromActorWhenStopped() {
		val manual = createManualScheduler()
		val actor = ActorImpl()
		manual.isActive = true
		manual.requestActingAfter(actor, 10, createActorData())
		manual.requestActingAfter(actor, 20, createActorData())
		assertNotNull(actor.scheduledRequest)

		manual.isActive = false

		assertNull(actor.scheduledRequest)
		manual.dispose()
	}

	@Test
	fun shouldScheduleSameActorInTwoSchedulers() {
		val first = createManualScheduler()
		val second = createManualScheduler()
		val calls = mutableListOf<Pair<SignalHandler, ActorData>>()
		val actor = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				calls.add(signalHandler to data)
				signalHandler.actingDone(this, data)
			}
		}
		first.isActive = true
		second.isActive = true
		val firstData = createActorData()
		val secondData = createActorData()
		val laterSecondData = createActorData()
		first.requestActingAfter(actor, 10, firstData)
		second.requestActingAfter(actor, 20, laterSecondData)
		second.requestActingAfter(actor, 5, secondData)

		while (!second.isQueueEmpty) second.execute()
		while (!first.isQueueEmpty) first.execute()

		assertEquals(listOf<Pair<SignalHandler, ActorData>>(second to secondData, second to laterSecondData, first to firstData), calls)
		assertNull(actor.scheduledRequest)
		first.dispose()
		second.dispose()
	}

	@Test
	fun shouldReportFailingActorAndContinueWithLaterSlots() {
		val manual = createManualScheduler()
		val issues = mutableListOf<IssueImpl>()
		eventBus.register(IssueImpl::class) { issues.add(it) }
		var laterCalls = 0
		val failing = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) = throw IllegalStateException("boom")
		}
		val later = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				laterCalls++
				signalHandler.actingDone(this, data)
			}
		}
		manual.isActive = true
		manual.requestActingAfter(failing, 10, createActorData())
		manual.requestActingAfter(later, 20, createActorData())

		manual.execute()
		manual.execute()

		assertEquals(1, laterCalls)
		assertTrue(manual.isQueueEmpty)
		assertEquals(1, issues.size)
		assertTrue(issues.single().description!!.contains("boom"))
		manual.dispose()
	}

	@Test
	fun shouldPropagateActorFailuresWhenNotContained() {
		val manual = SchedulerImpl(
			scheduler.systemSpeedCategory,
			timeService,
			eventBus,
			NoiseGeneratorHolder(NoNoiseGenerator(), eventBus),
			task = ManualSchedulerTask(),
			containActorFailures = false,
		).apply { isSingleStepMode = true }
		val failing = object : ActorImpl() {
			override fun act(signalHandler: SignalHandler, data: ActorData) = throw IllegalStateException("boom")
		}
		manual.isActive = true
		manual.requestActingAfter(failing, 10, createActorData())

		assertFailsWith<IllegalStateException> { manual.execute() }
		manual.dispose()
	}

	@Test
	fun shouldReportZeroDelayOscillationOnceWithInvolvedActors() {
		val manual = createManualScheduler()
		val issues = mutableListOf<IssueImpl>()
		eventBus.register(IssueImpl::class) { issues.add(it) }
		// Two actors re-triggering each other without delay, like cross-coupled zero-delay gates
		lateinit var b: ActorImpl
		val a = object : ActorImpl(id = 1) {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				signalHandler.actingDone(this, data)
				signalHandler.requestActingAfter(b, 0, data)
			}
		}
		b = object : ActorImpl(id = 2) {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				signalHandler.actingDone(this, data)
				signalHandler.requestActingAfter(a, 0, data)
			}
		}
		manual.isActive = true
		manual.initializationDeadline = 100
		manual.requestActingAfter(a, 10, createActorData())

		repeat(SchedulerImpl.OSCILLATION_WAVE_LIMIT + 1_000) { manual.execute() }

		assertEquals(1, issues.size)
		val origin = issues.single().origin
		assertTrue(origin.contains("(1)") && origin.contains("(2)"), origin)
		assertEquals(10L, manual.executionTime)
		manual.dispose()
	}

	@Test
	fun shouldNotReportOscillationForDeepZeroDelayChain() {
		val manual = createManualScheduler()
		val issues = mutableListOf<IssueImpl>()
		eventBus.register(IssueImpl::class) { issues.add(it) }
		// A chain of 2000 zero-delay actors settles well below the oscillation limit
		val chain = ArrayList<ActorImpl>()
		repeat(2_000) { index ->
			chain.add(object : ActorImpl(id = index) {
				override fun act(signalHandler: SignalHandler, data: ActorData) {
					signalHandler.actingDone(this, data)
					chain.getOrNull(index + 1)?.let { signalHandler.requestActingAfter(it, 0, data) }
				}
			})
		}
		manual.isActive = true
		manual.requestActingAfter(chain.first(), 10, createActorData())
		while (!manual.isQueueEmpty) manual.execute()

		assertTrue(issues.isEmpty())
		manual.dispose()
	}

	private fun createManualScheduler(): SchedulerImpl = SchedulerImpl(
		scheduler.systemSpeedCategory,
		timeService,
		eventBus,
		NoiseGeneratorHolder(NoNoiseGenerator(), eventBus),
		task = ManualSchedulerTask(),
	).apply { isSingleStepMode = true }

	/** ---- [SchedulerImplTest] */

	private fun createActor(isBreakpoint: Boolean = true, propagationDelay: Long = 0): Actor {
		val actor = spy<Actor>(ActorImpl())
		actor.propagationDelay = LongValueImpl(propagationDelay)
		every { actor.isBreakpoint } returns isBreakpoint
		return actor
	}

	private fun createActorData(): ActorData = SimpleActorData()

	/** An [ActorData] that only data of the same [key] can replace, like changes of one input. */
	private class KeyedActorData(val key: String) : ActorData {
		override fun dataToString(): String = key
		override fun isReplaceableBy(later: ActorData): Boolean = later is KeyedActorData && later.key == key
	}

	/**
	 * An [Actor] that does an animation and requires to be called with
	 * [Actor.actingDone], in which it requests scheduling of a target [Actor]
	 */
	private inner class ForwardingActor(
		private val target: Actor,
		private val targetPropDelay: Long = 100
	) : Actor {

		var actingCalled: Boolean = false

		/** ---- [Actor] interface */

		override val id: Int get() = 0

		override var executionError: ExecutionError? = null

		override var state: ActorState = ActorState.NonExecuting
			private set

		override var propagationDelay: LongValue = LongValueImpl(100L)

		override val isBreakpoint: Boolean get() = true

		override fun addActorListener(l: ActorListener) { }

		override fun removeActorListener(l: ActorListener) { }

		override fun executionInitialize(signalHandler: SignalHandler) { }

		override fun executionStart(signalHandler: SignalHandler) {
			state = ActorState.Idle
		}

		override fun act(signalHandler: SignalHandler, data: ActorData) {
			state = ActorState.Acting
			actingCalled = true
		}

		override fun actingVisualized(signalHandler: SignalHandler, l: ActorListener, data: ActorData?) { }

		override fun actingDone(signalHandler: SignalHandler, data: ActorData?) {
			state = ActorState.Idle
			signalHandler.requestActingAfter(target, targetPropDelay, createActorData())
		}

		override fun executionStopped(signalHandler: SignalHandler) {
			state = ActorState.NonExecuting
		}
	}
}
