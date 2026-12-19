package io.antarescircuit.jabbah.execution.scheduler

import io.antarescircuit.jabbah.base.*
import io.antarescircuit.jabbah.base.Issue
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.event.EventHandler
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.time.ControlledTimeService
import io.antarescircuit.jabbah.base.time.SystemSpeedPauseEvent
import io.antarescircuit.jabbah.base.time.TimeService
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ExecutionErrorHandler
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.execution.actor.ActorImpl
import io.antarescircuit.jabbah.execution.actor.ActorListener
import io.antarescircuit.jabbah.execution.issue.IssueCollectorEvent
import io.antarescircuit.jabbah.execution.module.ExecutionModule
import io.antarescircuit.jabbah.execution.noise.NoNoiseGenerator
import io.antarescircuit.jabbah.execution.noise.NoiseGeneratorHolder
import io.antarescircuit.jabbah.execution.scheduler.ExecutionStepResult.Companion.NOT_RECALCULATED_BREAKPOINT
import io.antarescircuit.jabbah.execution.scheduler.ExecutionStepResult.Companion.NOT_RECALCULATED_NO_BREAKPOINT
import io.antarescircuit.jabbah.execution.scheduler.ExecutionStepResult.Companion.RECALCULATED_NO_BREAKPOINT
import io.antarescircuit.jabbah.execution.scheduler.SchedulerActivationState.ACTIVE
import io.antarescircuit.jabbah.execution.scheduler.SchedulerActivationState.PASSIVE
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.execution.speed.SystemSpeedCategory
import io.antarescircuit.jabbah.execution.speed.SystemSpeedCategoryEvent
import kotlin.math.max
import kotlin.math.min
import kotlin.reflect.KClass

/**
 * Standard implementation of the [Scheduler] interface.
 */
class SchedulerImpl(
	private val currentSystemSpeedCategory: CurrentSystemSpeedCategory,
	private val timeService: TimeService = BaseModule.timeService,
	override val eventBus: EventBus = BaseModule.eventBus,
	private val noiseGeneratorHolder: NoiseGeneratorHolder = ExecutionModule.noiseGeneratorHolder,
	private val task: SchedulerTask = ExecutionModule.schedulerTaskFactory.invoke(currentSystemSpeedCategory, eventBus),
	private val executionErrorHandler: ExecutionErrorHandlerImpl = ExecutionErrorHandlerImpl(),
	isDeepExecution: Boolean = true,
	/**
	 * `true` to turn exceptions thrown by [Actor]s into [Issue]s so the simulation can continue,
	 * `false` to propagate them, e.g. for controlled runs that report failures themselves.
	 */
	private val containActorFailures: Boolean = true,
) : Scheduler, ExecutionErrorHandler by executionErrorHandler {

	companion object {
		private val LOG by logger(SchedulerImpl::class)
		private const val SETTING_STOP_ON_ISSUE = "execution.scheduler.stopOnIssue"
		const val SETTING_ENABLE_SOFT_BREAKPOINTS = "execution.scheduler.enableSoftBreakpoints"
		private const val SETTING_ENABLE_SIMULATION_TIME_STATUS_BAR = "execution.scheduler.enableSimulationTimeStatusBar"

		/**
		 * Number of execution waves at the same simulation time after which the circuit is considered
		 * oscillating. Zero-delay feedback loops never advance time and would otherwise starve all later events.
		 */
		const val OSCILLATION_WAVE_LIMIT = 10_000

		/** Also bound startup feedback with nonzero delays, which is not a zero-time oscillation. */
		const val INITIALIZATION_WAVE_LIMIT = 100_000

		/** Number of additional waves used to collect the [Actor]s involved in an oscillation. */
		private const val OSCILLATION_COLLECT_WAVES = 100

		private const val MAX_REPORTED_OSCILLATION_ACTORS = 10
	}

	/**
	 * Direct binary min-heap of pending [Slot]s ordered by strictly unique ascending [Slot.relativeTime].
	 * Intrusive [Slot.heapIndex] avoids wrapper allocations and makes non-head removal O(log n).
	 */
	private var slotHeap = arrayOfNulls<Slot>(64)
	private var slotCount = 0

	/** Avoid scanning all pending slots for every propagated signal. */
	private val slotsByTime = LongKeyMap<Slot>()

	/** Reusable snapshot list for top-level [executeStep] waves, avoiding an ArrayList allocation per step. */
	private val actableBuffer = ArrayList<Request>(16)

	/**
	 * Whether [LOG] traces, refreshed by [refreshTraceEnabled] when the simulation starts or resumes. Asking the
	 * logging framework for every [Actor] request is a considerable part of the simulation time.
	 */
	private var isTraceEnabled: Boolean = LOG.isTraceEnabled()

	/** The [Slot] most recently added or found by [getSlotAt], see there. */
	private var lastSlot: Slot? = null

	/**
	 * The first pending [Request] of each [Actor], chained by [Request.nextOfActor]; mostly just one. Most
	 * [Actor]s keep their first [Request] in [ActorImpl.scheduledRequest] instead, see [firstRequestOf]. This map
	 * holds it only for other [Actor]s, and for an [ActorImpl] already scheduled by another [SchedulerImpl].
	 */
	private val requestsByActor = HashMap<Actor, Request>()

	/** The [Request] whose [Actor] is acting right now, which usually reports [actingDone] synchronously. */
	private var actingRequest: Request? = null

	private val initializationActions = mutableListOf<() -> Unit>()
	private var executionDepth = 0
	private var actingInitializationRequest = false
	private var initializationWaves = 0
	private var initializationFailed = false
	private val initializingActors = LinkedHashSet<Actor>()

	override var isInitializing: Boolean = false
		private set

	override val isInitializationEvent: Boolean get() = isInitializing || actingInitializationRequest

	override var initializationDeadline: Long? = null
		set(value) {
			require(value == null || value >= 0) { "Initialization deadline must not be negative" }
			field = value?.takeIf { it > 0 }
		}

	/** Determines whether this [Scheduler] is active or not.*/
	private var activationState: SchedulerActivationState = PASSIVE

	/** The relative time [in ns] since execution has been started. */
	private var relativeTime: Long = 0

	private val formattedRelativeTime: String get() = StringUtils.formatLong(relativeTime)

	/** Holds the absolute real time in nanoseconds of when the execution has been started.*/
	private var realStartTime: Long = 0

	/** The time (ns) when execution has been paused. Used to "freeze" real time while [SystemSpeed.isPaused] is `true`.*/
	private var pauseTime: Long = 0

	/** The duration (ns) while execution was paused. Used to "freeze" real time while [SystemSpeed.isPaused] is `true` */
	private var accumulatedPauseTime: Long = 0

	private val issueCollectorListener: EventHandler<IssueCollectorEvent> = {
		if (isActive && isStopOnIssue && it.issue != null) {
			systemSpeedCategory.systemSpeed.pause()
			System.invokeLater {
				LOG.trace("execution stopped due to Issue '${it.issue.name}'")
				eventBus.post(ExecutionStoppedOnIssueEvent(it.issue, this))
			}
		}
	}

	private val breakListener: EventHandler<BreakEvent> = {
		hardBreakpointReceived = true
		if (isSingleStepMode) {
			isInBreakpoint = true
		}
	}

	private val pauseEventListener: EventHandler<SystemSpeedPauseEvent> = {
		if (isActive && it.source === currentSystemSpeedCategory.systemSpeed) {
			if (it.isPaused) {
				handlePaused()
			} else {
				handleResumed()
			}
		}
	}

	private val systemSpeedCategoryHandler: EventHandler<SystemSpeedCategoryEvent> = {
		if (it.source === currentSystemSpeedCategory) {
			LOG.trace("${StringUtils.formatLong(executionTime)} ns: SpeedCategory changed to '${currentSystemSpeedCategory.systemSpeedCategory.customName}'")
			// Animated (Explore) or CPU-bound simulations fall behind real time; the new speed starts from here instead of
			// racing to catch up
			syncRealTime(onlyIfAhead = false)
			if (!displaySimulationTime) {
				clearSimulationTimeStatus()
			} else {
				publishSimulationTimeStatus()
			}
		}
	}

	private val displaySimulationTime: Boolean get() =
		isSingleStepMode || isSimulationTimeStatusEnabled && currentSystemSpeedCategory.systemSpeedCategory >= SystemSpeedCategory.Observe

	private val schedulerListeners = mutableListOf<SchedulerListener>()

	/** The simulation time of the last executed wave, used for oscillation detection. */
	private var lastWaveTime: Long = -1

	/** The number of consecutive waves executed at [lastWaveTime]. */
	private var sameTimeWaves: Int = 0

	/** The [Actor]s collected while confirming an oscillation at [lastWaveTime]. */
	private val oscillatingActors = LinkedHashSet<Actor>()

	init {
		task.bind(this)

		eventBus.register(IssueCollectorEvent::class, issueCollectorListener)
		eventBus.register(BreakEvent::class, breakListener)
		eventBus.register(SystemSpeedPauseEvent::class, pauseEventListener)
		eventBus.register(SystemSpeedCategoryEvent::class, systemSpeedCategoryHandler)
	}

	override fun dispose() {
		// Deactivate first, so that listeners (e.g. running signal animations) are told to stop and late
		// requests are ignored instead of restarting the task.
		isActive = false
		eventBus.unregister(issueCollectorListener)
		eventBus.unregister(breakListener)
		eventBus.unregister(pauseEventListener)
		eventBus.unregister(systemSpeedCategoryHandler)
		task.dispose()
	}

	/** ---- [Scheduler] interface */

	override val systemSpeedCategory: CurrentSystemSpeedCategory get() = currentSystemSpeedCategory

	override val numberOfRemainingSlots: Int get() = slotCount

	override val isQueueEmpty: Boolean get() = slotCount == 0

	override val hasDeferredExecutionError: Boolean get() = executionErrorHandler.executionErrorCount > 0

	override var isActive: Boolean
		get() = activationState == ACTIVE
		set(value) {
			if (value == isActive) {
				return
			}
			if (value) {
				start()
			} else {
				stop()
			}
			Status.set(StatusType.Small, null)
		}

	override var isSingleStepMode: Boolean = false
		set(value) {
			if (value != field) {
				field = value
				if (!value) syncRealTime(onlyIfAhead = true)
				eventBus.post(SchedulerSingleStepModeEvent(this))
				startTaskIfNeeded()
			}
		}

	/**
	 * Moves the real time reference to the simulation time. Steps run ahead of real time, as they don't wait for it:
	 * when stepping ends, real time is moved forward, so that the simulation continues right away instead of waiting
	 * until real time catches up. Unless [onlyIfAhead], a simulation behind real time continues from its time, too.
	 */
	private fun syncRealTime(onlyIfAhead: Boolean) {
		if (!isActive) return
		val paused = currentSystemSpeedCategory.systemSpeed.isPaused
		val realTime = (if (paused) pauseTime else timeService.nowNanos()) - realStartTime - accumulatedPauseTime
		val ahead = relativeTime - realTime
		if (ahead > 0 || !onlyIfAhead) accumulatedPauseTime -= ahead
	}

	/**
	 * Set to `true` if an [Actor] requests a breakpoint, but the system has to defer the breakpoint
	 * until all running signal flow animations of the current [Slot] have been completed. Otherwise,
	 * slight differences in the duration of these animations would lead to pausing slower animations
	 * on their way, which is not desired.
	 */
	private var isInBreakpointPending: Boolean = false

	override var isInBreakpoint: Boolean = false
		private set(value) {
			if (field == value) {
				return
			}
			field = value
			if (field) {
				isInBreakpointPending = false
				currentSystemSpeedCategory.systemSpeed.pause()
			}
			LOG.trace("isInBreakpoint is $field")
			eventBus.post(BreakpointEvent(this))
		}

	private var hardBreakpointReceived: Boolean = false

	override var isStopOnIssue: Boolean = BaseModule.settings.getBoolean(SETTING_STOP_ON_ISSUE, true)
		set(value) {
			if (field == value) {
				return
			}
			field = value
			BaseModule.settings.set(SETTING_STOP_ON_ISSUE, field)
			eventBus.post(StopOnIssueEvent(this, field))
		}

	override var isSimulationTimeStatusEnabled: Boolean = BaseModule.settings.getBoolean(
		SETTING_ENABLE_SIMULATION_TIME_STATUS_BAR, false)
		set(value) {
			if (field == value) {
				return
			}
			field = value
			if (field) {
				publishSimulationTimeStatus()
			} else {
				clearSimulationTimeStatus()
			}
			BaseModule.settings.set(SETTING_ENABLE_SIMULATION_TIME_STATUS_BAR, field)
			eventBus.post(SimulationTimeStatusEnabledEvent(this))
		}

	override var isSoftBreakpointsEnabled: Boolean = BaseModule.settings.getBoolean(SETTING_ENABLE_SOFT_BREAKPOINTS, false)
		set(value) {
			if (field == value) {
				return
			}
			field = value
			BaseModule.settings.set(SETTING_ENABLE_SOFT_BREAKPOINTS, field)
			eventBus.post(EnableSoftBreakpointsEvent(this))
		}

	override var softBreakpointsArmTime: Long = 0

	/**
	 * Selects further [Actor]s whose acting ends a single step, e.g. clocks; see [checkForBreakpoint]. Also consulted
	 * for the first slot that a single step runs after a pause, which acts whatever it returns.
	 */
	var stepBreakpoint: ((Actor) -> Boolean)? = null

	override fun addListener(listener: SchedulerListener) {
		if (!schedulerListeners.contains(listener)) {
			schedulerListeners.add(listener)
		}
	}

	override fun removeListener(listener: SchedulerListener) {
		schedulerListeners.remove(listener)
	}

	override fun notifyListeners(source: Any) {
		if (schedulerListeners.isEmpty()) return
		val event = SchedulerEvent(this, source)
		for (i in 0 until schedulerListeners.size) {
			schedulerListeners[i].handle(event)
		}
	}

	override fun execute(): ExecutionStepResult {
		return executeImpl(resume = false)
	}

	override fun proceedTo(time: Long, maxIteration: Int) {
		LOG.trace("Proceed to ${StringUtils.formatLong(time)} ns")
		var i = 0
		while (slotCount > 0 && executionTime < time && i < maxIteration) {
			execute()
			i++
		}
		// Repeat because time freezing slots update relative time at the end of executionStep
		execute()
	}

	/** Returns the [Actor]s scheduled in the next pending slot, e.g. to diagnose a circuit that doesn't settle. */
	fun nextScheduledActors(): List<Actor> = heapPeek()?.getRequests()?.map { it.actor }.orEmpty()

	override fun printSchedule() {
		LOG.info("Scheduling queue at $formattedRelativeTime ns")
		heapElements().forEach { it.print() }
	}

	override fun resetExecutionTime() {
		if (!isQueueEmpty) {
			throw IllegalStateException("Cannot reset execution time on non-empty queue")
		}
		relativeTime = 0
		//postSchedulerStateEvent()
	}

	/** ---- [SignalHandler] interface */

	override var isDeepExecution: Boolean = isDeepExecution

	override val executionTime: Long get() = relativeTime

	override var executionContext: Any? = null

	override val isLogTrace: Boolean get() = isTraceEnabled

	override val isStateHidden: Boolean
		get() = !currentSystemSpeedCategory.systemSpeed.isPaused &&
			!(activationState == ACTIVE && (isSingleStepMode || currentSystemSpeedCategory.systemSpeedCategory > SystemSpeedCategory.Use))

	override fun logTrace(clazz: KClass<*>, id: Int, msg: () -> String) {
		if (isTraceEnabled) {
			LOG.trace("${StringUtils.formatLong(executionTime)} ns [${clazz.simpleName} ($id)]: ${msg.invoke()}")
		}
	}

	override fun logActorTrace(actor: Actor, msg: () -> String) {
		if (isTraceEnabled) {
			LOG.trace("${StringUtils.formatLong(executionTime)} ns [${System.getClass(actor).simpleName} (${actor.id})]: ${msg.invoke()}")
		}
	}

	override fun requestActingAfter(actor: Actor, delay: Long, data: ActorData) {
		requestActingImpl(actor, delay, data)
	}

	override fun afterInitialization(action: () -> Unit) {
		if (!isActive) return
		if (isInitializing) {
			initializationActions.add(action)
		} else {
			action()
		}
	}

	override fun actPrematurely(actor: Actor, data: ActorData?) {
		executionDepth++
		try {
			val request = nextRequestOf(actor)
			if (request != null && request.isActable) {
				logActorTrace(request.actor) { "Executing prematurely" }
				// Pending data belongs to the same request, so it is acted upon prematurely as well
				do {
					act(request.slot, request)
				} while (!request.isRemoved && request.isActable)
			}
		} finally {
			executionDepth--
			completeInitializationIfIdle()
		}
	}

	override fun actingDone(actor: Actor, data: ActorData?) {
		//logActorTrace(actor) { "Acting done" }
		val current = actingRequest
		val request = if (current != null && current.actor === actor && current.isActing && !current.isRemoved) {
			current
		} else {
			// Needed for processing 'actPrematurely', for asynchronous listeners, and for a request
			// already re-armed in the head slot
			actingRequestOf(actor) ?: firstRequestOf(actor)
		}
		if (request == null) {
			if (actor is ActorImpl) actor.actingDone(this, data) else actor.actingDone(this, data)
		} else if (request.isActing) {
			val slot = request.slot
			if (actor is ActorImpl) actor.actingDone(this, request.actorData) else actor.actingDone(this, request.actorData)
			slot.actingDone(actor, request)

			if (isInBreakpointPending && !slot.isActing) {
				isInBreakpoint = true
			}

			if (slot.empty) {
				removeSlot(slot)
				//postSchedulerStateEvent()
			}
		}
		// else: stale notification, e.g. a second animation of the same net finishing after the
		// request has been re-armed; removing the request would lose the new signal
		completeInitializationIfIdle()
	}

	/** Returns the acting [Request] of [actor], preferring the one of the executing head [Slot]. */
	private fun actingRequestOf(actor: Actor): Request? {
		val head = heapPeek()
		var found: Request? = null
		var request = firstRequestOf(actor)
		while (request != null) {
			if (request.isActing) {
				if (request.slot === head) return request
				if (found == null) found = request
			}
			request = request.nextOfActor
		}
		return found
	}

	/** Returns the earliest pending [Request] of [actor]. */
	private fun nextRequestOf(actor: Actor): Request? {
		var next: Request? = null
		var request = firstRequestOf(actor)
		while (request != null) {
			if (next == null || request.slot.relativeTime < next.slot.relativeTime) next = request
			request = request.nextOfActor
		}
		return next
	}

	/** Returns the first [Request] in the chain of pending [Request]s of [actor], see [requestsByActor]. */
	private fun firstRequestOf(actor: Actor): Request? {
		if (actor is ActorImpl) {
			val request = actor.scheduledRequest
			if (request is Request && request.scheduler === this) return request
		}
		return if (requestsByActor.isEmpty()) null else requestsByActor[actor]
	}

	/**
	 * Makes [request] the first in the chain of pending [Request]s of [actor], or ends the chain if `null`.
	 * An [ActorImpl] keeps it unless another [SchedulerImpl] uses its field or the chain already is in [requestsByActor].
	 */
	private fun setFirstRequest(actor: Actor, request: Request?) {
		if (actor is ActorImpl) {
			val current = actor.scheduledRequest
			if (current is Request && current.scheduler === this ||
					current == null && (requestsByActor.isEmpty() || !requestsByActor.containsKey(actor))) {
				actor.scheduledRequest = request
				return
			}
		}
		if (request == null) {
			requestsByActor.remove(actor)
		} else {
			requestsByActor[actor] = request
		}
	}

	/** Detaches all pending [Request]s from their [ActorImpl]s, so neither keeps the other alive. */
	private fun clearScheduledRequests() {
		slotsByTime.forEachValue { slot ->
			slot.getRequests().forEach { request ->
				val actor = request.actor
				if (actor is ActorImpl && actor.scheduledRequest === request) actor.scheduledRequest = null
			}
		}
	}

	override fun startDone() = completeInitializationIfIdle()

	private fun completeInitializationIfIdle() {
		// Tuning: isInitializing is checked first, because it is false for nearly every call
		if (!isInitializing || executionDepth != 0 || slotCount > 0) return
		completeInitialization()
	}

	private fun completeInitialization() {
		if (!isActive || !isInitializing || initializationFailed) return
		isInitializing = false
		val actions = initializationActions.toList()
		initializationActions.clear()
		for (action in actions) {
			if (!isActive) break
			action()
		}
	}

	private fun requestActingImpl(actor: Actor, delay: Long, data: ActorData) {
		if (!isActive) {
			return
		}
		if (isTraceEnabled) {
			logActorTrace(actor) { "Request to act after ${StringUtils.formatLong(delay)} ns" }
		}
		val noiseGen = noiseGeneratorHolder.current
		val noise = if (noiseGen is NoNoiseGenerator) 0L else noiseGen.noise(10).toLong()
		val schedulingTime = executionTime + delay + noise
		val slot = getSlotAt(schedulingTime)
		if (slot != null) {
			slot.addActor(actor, data)
		} else {
			addSlot(Slot(schedulingTime, actor, data))
			//postSchedulerStateEvent()
		}
		startTaskIfNeeded()
	}

	/** ---- [SchedulerImpl] */

	private fun handlePaused() {
		task.stop()
		pauseTime = timeService.nowNanos()
	}

	private fun handleResumed() {
		if (!isActive) {
			return
		}
		accumulatedPauseTime += (timeService.nowNanos() - pauseTime)
		refreshTraceEnabled()
		// The next slot acts without stopping: it is the one a breakpoint stopped at, or after a plain pause, stopping
		// there would make no progress. Then [stepBreakpoint] still learns about it, e.g. a clock edge that a step counts.
		if (!isInBreakpoint && isSingleStepMode) {
			heapPeek()?.takeIf { it.isExecutable }?.let { slot -> stepBreakpoint?.let { slot.hasActable(it) } }
		}
		executeImpl(resume = true)
		hardBreakpointReceived = false
		isInBreakpoint = false
		startTaskIfNeeded()
	}

	/**
	 * Proceeds the pushing time further and completing waiting [Actor]s until the queue is empty.
	 * Used only in testing for passing boot strapping activities before the real test can begin.
	 * Should only be used for test scenarios without cyclic [Actor] dependencies.
	 */
	fun proceedUntilQueueIsEmpty(
		timeService: ControlledTimeService,
		actorListener: ActorListener,
		maxIteration: Int = 1_000
	) {
		var i = 0
		while (slotCount > 0) {
			val slot = heapPeek()
			slot!!.getRequests().forEach {
				if (it.isActing) {
					it.actor.actingVisualized(this, actorListener)
				}
			}
			timeService.setTimeNanos(slot.relativeTime)
			execute()
			i++
			if (i > maxIteration) {
				throw IllegalStateException("max iteration count exceeded")
			}
		}
	}

	private fun postSchedulerEvent(actor: Actor) {
		if (isActive && schedulerListeners.isNotEmpty()) {
			notifyListeners(actor)
		}
	}

	/*
	private fun postSchedulerStateEvent() {
		if (displaySimulationTime) {
			publishSimulationTimeStatus()
		}
	}
	*/

	private fun publishSimulationTimeStatus() {
		Status.set(StatusType.Small, "${StringUtils.formatLong(relativeTime)} ns")
	}

	private fun clearSimulationTimeStatus() {
		Status.set(StatusType.Small, null)
	}

	private fun heapPeek(): Slot? = if (slotCount == 0) null else slotHeap[0]

	private fun heapAdd(slot: Slot) {
		val count = slotCount
		if (count == slotHeap.size) {
			slotHeap = slotHeap.copyOf(count * 2)
		}
		slotHeap[count] = slot
		slot.heapIndex = count
		slotCount = count + 1
		heapSiftUp(count)
	}

	private fun heapRemove(slot: Slot) {
		val idx = slot.heapIndex
		if (idx < 0) return
		slot.heapIndex = -1
		val newCount = slotCount - 1
		slotCount = newCount
		if (idx < newCount) {
			val last = slotHeap[newCount]!!
			slotHeap[newCount] = null
			slotHeap[idx] = last
			last.heapIndex = idx
			if (idx > 0 && last.relativeTime < slotHeap[(idx - 1) ushr 1]!!.relativeTime) {
				heapSiftUp(idx)
			} else {
				heapSiftDown(idx)
			}
		} else {
			slotHeap[idx] = null
		}
	}

	private fun heapSiftUp(start: Int) {
		var idx = start
		val slot = slotHeap[idx]!!
		val time = slot.relativeTime
		while (idx > 0) {
			val parentIdx = (idx - 1) ushr 1
			val parent = slotHeap[parentIdx]!!
			if (time >= parent.relativeTime) break
			slotHeap[idx] = parent
			parent.heapIndex = idx
			idx = parentIdx
		}
		slotHeap[idx] = slot
		slot.heapIndex = idx
	}

	private fun heapSiftDown(start: Int) {
		var idx = start
		val slot = slotHeap[idx]!!
		val time = slot.relativeTime
		val half = slotCount ushr 1
		while (idx < half) {
			var childIdx = (idx shl 1) + 1
			var child = slotHeap[childIdx]!!
			val rightIdx = childIdx + 1
			if (rightIdx < slotCount) {
				val right = slotHeap[rightIdx]!!
				if (right.relativeTime < child.relativeTime) {
					childIdx = rightIdx
					child = right
				}
			}
			if (time <= child.relativeTime) break
			slotHeap[idx] = child
			child.heapIndex = idx
			idx = childIdx
		}
		slotHeap[idx] = slot
		slot.heapIndex = idx
	}

	private fun heapClear() {
		for (i in 0 until slotCount) {
			slotHeap[i]?.heapIndex = -1
			slotHeap[i] = null
		}
		slotCount = 0
	}

	private fun heapElements(): List<Slot> {
		val list = ArrayList<Slot>(slotCount)
		for (i in 0 until slotCount) {
			list.add(slotHeap[i]!!)
		}
		list.sortBy { it.relativeTime }
		return list
	}

	private fun addSlot(slot: Slot) {
		if (isTraceEnabled) {
			LOG.trace("Add slot ${StringUtils.formatLong(slot.relativeTime)}")
		}
		heapAdd(slot)
		slotsByTime[slot.relativeTime] = slot
		lastSlot = slot
	}

	/** Removes a pending [Slot], including one completed prematurely. */
	private fun removeSlot(slot: Slot) {
		// A synchronous actor may already have removed this slot and scheduled another at the same time.
		if (slotsByTime[slot.relativeTime] !== slot) return
		if (isTraceEnabled) {
			LOG.trace("Remove slot ${StringUtils.formatLong(slot.relativeTime)}")
		}
		heapRemove(slot)
		slotsByTime.remove(slot.relativeTime)
		if (slotCount == 0) {
			task.stop()
		}
		executionErrorHandler.reevaluateExecutionErrors(slotCount == 0, this)
	}

	/**
	 * Returns the pending [Slot] at the specified simulation time in O(1). Requests mostly target the
	 * executing head [Slot] or the [Slot] of the previous request, which are checked without a map lookup.
	 */
	private fun getSlotAt(relativeTime: Long): Slot? {
		val head = heapPeek()
		if (head != null && head.relativeTime == relativeTime) {
			return head
		}
		val last = lastSlot
		if (last != null && last.isQueued && last.relativeTime == relativeTime) {
			return last
		}
		return slotsByTime[relativeTime]?.also { lastSlot = it }
	}

	/** Resets the [Scheduler].*/
	private fun reset() {
		isInitializing = false
		initializationDeadline = null
		initializationActions.clear()
		initializationWaves = 0
		initializationFailed = false
		initializingActors.clear()
		relativeTime = 0
		lastWaveTime = -1
		sameTimeWaves = 0
		oscillatingActors.clear()
		softBreakpointsArmTime = 0
		clearScheduledRequests()
		heapClear()
		slotsByTime.clear()
		lastSlot = null
		requestsByActor.clear()
		actingRequest = null
		executionErrorHandler.reset()
	}

	/** Picks up log level changes, e.g. from the preferences, made while the simulation was stopped or paused. */
	private fun refreshTraceEnabled() {
		isTraceEnabled = LOG.isTraceEnabled()
	}

	private fun start() {
		eventBus.post(SchedulerActivationStatePreparationEvent(this))
		LOG.trace("Scheduler started")
		refreshTraceEnabled()
		reset()
		realStartTime = timeService.nowNanos()
		pauseTime = 0
		accumulatedPauseTime = 0
		currentSystemSpeedCategory.systemSpeed.resume()
		isInBreakpoint = false
		isInBreakpointPending = false
		hardBreakpointReceived = false
		activationState = ACTIVE
		isInitializing = true
		startTaskIfNeeded()
		eventBus.post(SchedulerActivationStateEvent(this))
	}

	private fun startTaskIfNeeded() {
		if (!currentSystemSpeedCategory.systemSpeed.isPaused) {
			task.startIfNeeded()
		}
	}

	private fun stop() {
		LOG.trace("Scheduler stopped")
		task.stop()
		activationState = PASSIVE
		isInBreakpoint = false
		eventBus.post(SchedulerActivationStateEvent(this))
		reset()
		eventBus.post(SchedulerActivationStatePreparationEvent(this))
	}

	private fun updateRelativeTime(relativeTime: Long) {
		val newRelativeTime = max(relativeTime, this.relativeTime)
		if (newRelativeTime > this.relativeTime) {
			this.relativeTime = newRelativeTime
			if (isTraceEnabled) {
				LOG.trace("${StringUtils.formatLong(executionTime)} ns Updated relative time")
			}
			if (displaySimulationTime) {
				publishSimulationTimeStatus()
			}
			executionErrorHandler.reevaluateExecutionErrors(slotCount == 0, this)
		}
	}

	private fun getRelativeRealTime(): Long = timeService.nowNanos() - realStartTime - accumulatedPauseTime

	/**
	 * Executes all [Request]s of the next executable [Slot] if not suspended by a breakpoint.
	 * @param resume `true` if the current breakpoint has already been handled, and the execution is to be resumed
	 */
	private fun executeImpl(resume: Boolean): ExecutionStepResult {
		executionDepth++
		try {
			return executeStep(resume)
		} finally {
			executionDepth--
			completeInitializationIfIdle()
		}
	}

	private fun executeStep(resume: Boolean): ExecutionStepResult {
		val optionalSlot = heapPeek()
		if (optionalSlot == null) {
			if (!isInitializing) {
				updateRelativeTime(getRelativeRealTime())
			}
			return NOT_RECALCULATED_NO_BREAKPOINT
		}

		val slot: Slot = optionalSlot
		val deadline = initializationDeadline
		if (isInitializing && !initializationFailed && deadline != null && slot.relativeTime >= deadline) {
			// Treat the deadline as its own scheduling boundary, before any actor at that time.
			// Do not wait for a later clock event, or manufacture a signal transition when arming.
			if (isSingleStepMode || getRelativeRealTime() >= deadline) {
				updateRelativeTime(deadline)
				completeInitialization()
			} else {
				updateRelativeTime(min(getRelativeRealTime(), deadline))
			}
			return NOT_RECALCULATED_NO_BREAKPOINT
		}

		if (!slot.isExecutable) {
			updateRelativeTime(slot.relativeTime)
			// TODO Can we pause the Timer here?
			return NOT_RECALCULATED_NO_BREAKPOINT
		}

		// Resynchronize relative time with real time (only needed when the slot is ahead of relativeTime)
		if (slot.relativeTime > relativeTime) {
			updateRelativeTime(min(slot.relativeTime, getRelativeRealTime()))
		}

		var recalculated = false

		// When stepping, we don't wait for real time. When not in stepping mode, we wait until
		// real time has reached the simulation time, so that [Actors] like slow timers have a chance
		// to seem to behave in real time.

		if (isSingleStepMode || slot.relativeTime <= relativeTime) {
			if (slot.relativeTime > relativeTime) {
				updateRelativeTime(slot.relativeTime)
			}

			// Check for a breakpoint. If any of the Actors requests a break, skip the entire
			// slot and continue only upon the next resume.
			if (!resume && checkForBreakpoint(slot)) {
				// LOG.trace("Stop task because breakpoint detected")
				task.stop()
				if (slot.isActing) {
					// Defer pausing until all acting Actors are done
					isInBreakpointPending = true
				} else {
					isInBreakpoint = true
				}
				return NOT_RECALCULATED_BREAKPOINT
			}

			isInBreakpoint = false

			// Snapshot actable requests to avoid modification during Request.act(); reuse buffer at top level.
			val reuseBuffer = executionDepth == 1
			val actable = if (reuseBuffer) {
				actableBuffer.clear()
				slot.fillActableRequests(actableBuffer)
				actableBuffer
			} else {
				slot.getActableRequests()
			}
			try {
				for (i in 0 until actable.size) {
					act(slot, actable[i])
				}
				detectOscillation(slot.relativeTime, actable)
				detectUnsettledInitialization(actable)
			} finally {
				if (reuseBuffer) actableBuffer.clear()
			}

			if (slot.empty) {
				removeSlot(slot)
			}
			recalculated = true
		} else {
			updateRelativeTime(min(getRelativeRealTime(), slot.relativeTime))
		}
		//postSchedulerStateEvent()

		return if (recalculated) RECALCULATED_NO_BREAKPOINT else NOT_RECALCULATED_NO_BREAKPOINT
	}

	/** Lets [request] act. A failing [Actor] is reported and dropped instead of blocking its [Slot] forever. */
	private fun act(slot: Slot, request: Request) {
		if (!containActorFailures) {
			request.act()
			return
		}
		try {
			request.act()
		} catch (e: Exception) {
			val actor = request.actor
			LOG.error("${StringUtils.formatLong(executionTime)} ns: ${actor.diagnosticName} failed while acting", e)
			slot.removeRequest(request)
			if (slot.empty) removeSlot(slot)
			eventBus.post(IssueImpl(
				severity = IssueSeverity.Error,
				name = Translations.getString("execution.issue.actorFailed.name"),
				description = Translations.getString("execution.issue.actorFailed.desc", e.message ?: System.getClass(e).simpleName ?: ""),
				origin = actor.diagnosticName,
				context = null,
			))
		}
	}

	/**
	 * Counts consecutive waves at the same simulation time. Beyond [OSCILLATION_WAVE_LIMIT], collects the
	 * [Actor]s acting in further waves and reports them once as an oscillation, which pauses the simulation
	 * if "Pause on Issue" is enabled.
	 */
	private fun detectOscillation(time: Long, acted: List<Request>) {
		if (time != lastWaveTime) {
			lastWaveTime = time
			sameTimeWaves = 0
			if (oscillatingActors.isNotEmpty()) oscillatingActors.clear()
		}
		sameTimeWaves++
		if (sameTimeWaves <= OSCILLATION_WAVE_LIMIT) return
		if (sameTimeWaves <= OSCILLATION_WAVE_LIMIT + OSCILLATION_COLLECT_WAVES) {
			acted.forEach { oscillatingActors.add(it.actor) }
			return
		}
		if (sameTimeWaves == OSCILLATION_WAVE_LIMIT + OSCILLATION_COLLECT_WAVES + 1) {
			if (isInitializing) initializationFailed = true
			val names = oscillatingActors.map { it.diagnosticName }.sorted()
			val shown = names.take(MAX_REPORTED_OSCILLATION_ACTORS).joinToString(", ") +
				if (names.size > MAX_REPORTED_OSCILLATION_ACTORS) ", …" else ""
			LOG.warn("Oscillation at $formattedRelativeTime ns involving $shown")
			eventBus.post(IssueImpl(
				severity = IssueSeverity.Error,
				name = Translations.getString("execution.issue.oscillation.name"),
				description = Translations.getString("execution.issue.oscillation.desc", formattedRelativeTime, shown),
				origin = shown,
				context = null,
				data = oscillatingActors.toList(),
			))
		}
	}

	private fun detectUnsettledInitialization(acted: List<Request>) {
		// With an explicit deadline, advancing-time feedback is expected and need not become quiescent.
		// Zero-time feedback is still diagnosed by detectOscillation(), because it cannot reach the deadline.
		if (!isInitializing || initializationFailed || initializationDeadline != null) {
			return
		}
		initializationWaves++
		if (initializationWaves <= INITIALIZATION_WAVE_LIMIT) {
			return
		}
		acted.forEach { initializingActors.add(it.actor) }
		if (initializationWaves <= INITIALIZATION_WAVE_LIMIT + OSCILLATION_COLLECT_WAVES) {
			return
		}
		initializationFailed = true
		val actors = initializingActors.toList()
		val shown = actors.map { it.diagnosticName }.sorted().take(MAX_REPORTED_OSCILLATION_ACTORS).joinToString(", ")
		eventBus.post(IssueImpl(
			severity = IssueSeverity.Error,
			name = Translations.getString("execution.issue.initialization.name"),
			description = Translations.getString("execution.issue.initialization.desc", shown),
			origin = shown,
			context = null,
			data = actors,
		))
	}

	private fun checkForBreakpoint(slot: Slot): Boolean =
		isSingleStepMode
			&& executionTime > softBreakpointsArmTime
			&& (hardBreakpointReceived || isSoftBreakpointsEnabled && slot.hasActableBreakpoint()
				|| stepBreakpoint?.let { slot.hasActable(it) } == true)

	/**
	 * A [Slot] is an entry in the queue of the [Scheduler] and contains all [Request]s of [Actor]s
	 * that should be scheduled at a particular [relativeTime].
	 *
	 * The primary constructor creates a new [Slot] with the specified [Actor] as its first [Request].
	 *
	 * @property relativeTime the relative execution time (in ns) at which `actor` is to be scheduled
	 * @param actor the [Actor] for which the first [Request] is added to this [Slot]
	 * @param data the [ActorData] of the first [Request] to be added to this [Slot]
	 */
	private inner class Slot(
		val relativeTime: Long,
		actor: Actor,
		data: ActorData
	) {

		/** Index inside [slotHeap], or `-1` when not queued. */
		var heapIndex: Int = -1

		/** `true` while this [Slot] is contained in [slotHeap]. */
		val isQueued: Boolean get() = heapIndex >= 0

		/** Intrusive doubly-linked list of active [Request]s in arrival order, avoiding per-slot ArrayList allocation. */
		private var headRequest: Request? = null
		private var tailRequest: Request? = null

		/** The number of active [Request]s in this [Slot]. */
		private var size = 0

		val isExecutable: Boolean
			get() {
				var r = headRequest
				while (r != null) {
					if (r.isActable) return true
					r = r.nextInSlot
				}
				return false
			}

		val isActing: Boolean
			get() {
				var r = headRequest
				while (r != null) {
					if (r.isActing) return true
					r = r.nextInSlot
				}
				return false
			}

		val empty: Boolean get() = size == 0

		init {
			addRequest(actor, data)
		}

		fun hasActable(predicate: (Actor) -> Boolean): Boolean {
			var r = headRequest
			while (r != null) {
				if (r.isActable && predicate(r.actor)) return true
				r = r.nextInSlot
			}
			return false
		}

		fun hasActableBreakpoint(): Boolean {
			var r = headRequest
			while (r != null) {
				if (r.isActable) {
					val a = r.actor
					if (if (a is ActorImpl) a.isBreakpoint else a.isBreakpoint) return true
				}
				r = r.nextInSlot
			}
			return false
		}

		/** Returns a snapshot of the [Request]s of this [Slot], which may be changed while iterating it. */
		fun getRequests(): List<Request> {
			val list = ArrayList<Request>(size)
			var r = headRequest
			while (r != null) {
				list.add(r)
				r = r.nextInSlot
			}
			return list
		}

		/** Appends all [Request.isActable] requests of this [Slot] into [target]. */
		fun fillActableRequests(target: ArrayList<Request>) {
			var r = headRequest
			while (r != null) {
				if (r.isActable) target.add(r)
				r = r.nextInSlot
			}
		}

		/** Returns a snapshot of the [Request]s of this [Slot] that are [Request.isActable]. */
		fun getActableRequests(): List<Request> {
			val actable = ArrayList<Request>(size)
			fillActableRequests(actable)
			return actable
		}

		/**
		 * Adds the specified [Actor] and its [ActorData] as a new [Request] to this [Slot].
		 * If the [Actor] is already present, its [ActorData] is updated or, if it can't replace the
		 * present one (see [ActorData.isReplaceableBy]), acted upon in a later wave.
		 * */
		fun addActor(actor: Actor, data: ActorData) {
			val request = findRequest(actor)
			if (request == null) {
				addRequest(actor, data)
			} else if (!request.isActing && !request.hasPendingData && request.actorData.isReplaceableBy(data)) {
				request.reuse(data)
			} else {
				// Re-arming an acting request now would make the pending actingDone() remove the new request
				request.addPendingData(data, isInitializing)
			}
		}

		fun actingDone(actor: Actor, request: Request) {
			if (isTraceEnabled) logActorTrace(actor) { "Actor is done" }
			if (request.hasPendingData) {
				// Requested again while acting or with data it couldn't replace: keep the request for the next wave
				request.reuseNextPendingData()
			} else {
				removeRequest(request)
			}
			postSchedulerEvent(actor)
		}

		/** Drops [request] regardless of pending data, e.g. after its [Actor] failed. */
		fun removeRequest(request: Request) {
			if (request.isRemoved) return
			request.isRemoved = true
			size--
			val prev = request.prevInSlot
			val next = request.nextInSlot
			if (prev == null) headRequest = next else prev.nextInSlot = next
			if (next == null) tailRequest = prev else next.prevInSlot = prev
			request.prevInSlot = null
			request.nextInSlot = null
			unlinkFromActor(request)
		}

		fun findRequest(actor: Actor): Request? {
			var request = firstRequestOf(actor)
			while (request != null) {
				if (request.slot === this) return request
				request = request.nextOfActor
			}
			return null
		}

		/** Prints this [Slot] to the DEBUG log.*/
		fun print() {
			LOG.debug("\tSlot at ${StringUtils.formatLong(relativeTime)} ns with $size requests")
			getRequests().forEach { it.print() }
		}

		private fun addRequest(actor: Actor, data: ActorData) {
			val request = Request(this, actor, data)
			val tail = tailRequest
			if (tail == null) {
				headRequest = request
				tailRequest = request
			} else {
				tail.nextInSlot = request
				request.prevInSlot = tail
				tailRequest = request
			}
			size++
			val next = firstRequestOf(actor)
			setFirstRequest(actor, request)
			if (next != null) {
				request.nextOfActor = next
				next.previousOfActor = request
			}
		}

		/** Removes [request] from the chain of pending [Request]s of its [Actor], see [firstRequestOf]. */
		private fun unlinkFromActor(request: Request) {
			val previous = request.previousOfActor
			val next = request.nextOfActor
			if (previous == null) {
				setFirstRequest(request.actor, next)
			} else {
				previous.nextOfActor = next
			}
			next?.previousOfActor = previous
			request.previousOfActor = null
			request.nextOfActor = null
		}
	}

	private inner class Request(
		val slot: Slot,
		val actor: Actor,
		actorData: ActorData
	) {

		private var _isActing: Boolean = false

		var actorData: ActorData = actorData
			private set

		/** `true` if [actor] has already been asked to execute.*/
		val isActing: Boolean get() = _isActing

		val isActable: Boolean get() = !isActing

		/** The [SchedulerImpl] this [Request] belongs to, see [firstRequestOf]. */
		val scheduler: SchedulerImpl get() = this@SchedulerImpl

		/** `true` once this [Request] has been removed from its [slot]. */
		var isRemoved: Boolean = false

		/** Neighbors in [slot]'s intrusive arrival-ordered list. */
		var prevInSlot: Request? = null
		var nextInSlot: Request? = null

		/** Neighbors in the chain of pending [Request]s of [actor], see [firstRequestOf]. */
		var previousOfActor: Request? = null
		var nextOfActor: Request? = null

		/**
		 * Data of requests made while [isActing], or that couldn't replace [actorData], to be acted upon
		 * one after the other once acting is done, with whether each was made while initializing.
		 */
		private var pendingData: ArrayDeque<Pair<ActorData, Boolean>>? = null

		val hasPendingData: Boolean get() = pendingData?.isNotEmpty() == true

		private var initializationRequest = isInitializing

		fun reuse(actorData: ActorData, initializationRequest: Boolean = isInitializing) {
			this.actorData = actorData
			this.initializationRequest = initializationRequest
			_isActing = false
		}

		/** Adds [data] to be acted upon after the present data, replacing the last pending data if possible. */
		fun addPendingData(data: ActorData, initializationRequest: Boolean) {
			val pending = pendingData ?: ArrayDeque<Pair<ActorData, Boolean>>(2).also { pendingData = it }
			if (pending.isNotEmpty() && pending.last().first.isReplaceableBy(data)) {
				pending.removeLast()
			}
			pending.addLast(data to initializationRequest)
		}

		fun reuseNextPendingData() {
			val (data, initialization) = pendingData!!.removeFirst()
			reuse(data, initialization)
		}

		fun act() {
			if (!_isActing) {
				if (isTraceEnabled) logActorTrace(actor) { "Actor starts acting" }
				_isActing = true
				val previous = actingInitializationRequest
				val previousRequest = actingRequest
				actingInitializationRequest = initializationRequest
				actingRequest = this
				try {
					val a = actor
					if (a is ActorImpl) a.act(this@SchedulerImpl, actorData) else a.act(this@SchedulerImpl, actorData)
				} finally {
					actingInitializationRequest = previous
					actingRequest = previousRequest
				}
			}
		}

		/** Prints this [Request] to the INFO log.*/
		fun print() {
			LOG.info("\t\tRequest for ${actor::class.simpleName} with ID ${actor.id}, isActing=$_isActing")
		}
	}
}
