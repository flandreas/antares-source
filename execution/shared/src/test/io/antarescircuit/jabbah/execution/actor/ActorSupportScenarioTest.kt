package io.antarescircuit.jabbah.execution.actor

import io.antarescircuit.jabbah.execution.ExecutionTestRule
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode.autofill
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Scenario tests for [ActorSupport].
 */
class ActorSupportScenarioTest {

	@BeforeTest
	fun setup() {
		ExecutionTestRule.configure()
	}

	val signalHandler: SignalHandler = mock(autofill)

	@Test
	fun shouldRequestActing() {
		val actorSupport = ActorSupport(mock())
		val view1: ActorListener = mock(autofill)
		actorSupport.addListener(view1)
		val view2: ActorListener = mock(autofill)
		actorSupport.addListener(view2)

		actorSupport.requestActingAfter(signalHandler, 0, mock())

		verify { signalHandler.requestActingAfter(any(), any(), any()) }
		verify { view1.actingRequested(any(), any(), any()) }
		verify { view2.actingRequested(any(), any(), any()) }
	}

	@Test
	fun shouldAct() {
		val actor: Actor = mock()
		val actorSupport = ActorSupport(actor)
		val view1: ActorListener = mock(autofill)
		actorSupport.addListener(view1)
		val view2: ActorListener = mock(autofill)
		actorSupport.addListener(view2)

		val actorData: ActorData = mock()
		actorSupport.requestActingAfter(signalHandler, 0, actorData)
		actorSupport.notifyActed(signalHandler, actorData)

		verify { view1.acted(actor, signalHandler, actorData) }
		verify { view2.acted(actor, signalHandler, actorData) }
	}

	@Test
	fun shouldWaitForAllVisualizations() {
		val actor: Actor = mock()
		val actorSupport = ActorSupport(actor)
		val view1: ActorListener = mock(autofill)
		actorSupport.addListener(view1)
		val view2: ActorListener = mock(autofill)
		actorSupport.addListener(view2)

		val actorData: ActorData = mock()
		actorSupport.requestActingAfter(signalHandler, 0, actorData)
		actorSupport.notifyActed(signalHandler, mock())
		verify(exactly(0)) {signalHandler.actingDone(actor, actorData) }

		actorSupport.actingVisualized(signalHandler, view1, actorData)
		verify(exactly (0)) { signalHandler.actingDone(actor, actorData) }

		actorSupport.actingVisualized(signalHandler, view2, actorData)
		verify(exactly(1)) { signalHandler.actingDone(actor, actorData) }
	}

	@Test
	fun shouldCompleteSynchronousNestedActionDuringActed() {
		val actor: Actor = mock()
		val actorSupport = ActorSupport(actor)
		val outerData: ActorData = mock()
		val innerData: ActorData = mock()
		val completedData = mutableListOf<ActorData?>()
		val handler = object : SignalHandler by mock<SignalHandler>(autofill) {
			override fun actingDone(actor: Actor, data: ActorData?) {
				completedData.add(data)
			}
		}

		var nestedTriggered = false
		lateinit var listenerA: ActorListener
		lateinit var listenerB: ActorListener
		listenerA = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				if (data === outerData && !nestedTriggered) {
					nestedTriggered = true
					actorSupport.notifyActed(signalHandler, innerData)
				} else if (data === innerData) {
					actorSupport.actingVisualized(signalHandler, listenerA, data)
				}
			}
		}
		listenerB = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				if (data === innerData) {
					actorSupport.actingVisualized(signalHandler, listenerB, data)
				}
			}
		}

		actorSupport.addListener(listenerA)
		actorSupport.addListener(listenerB)

		actorSupport.notifyActed(handler, outerData)

		kotlin.test.assertTrue(
			completedData.contains(innerData),
			"Synchronous nested action inside acted() must complete its inner actingDone()"
		)
	}

	@Test
	fun shouldNotifyListenerRegisteredDuringRequestActingAfterAndRestoreOnLateVisualized() {
		val events = mutableListOf<String>()
		val actor = ActorImpl()
		val data: ActorData = mock()
		lateinit var second: ActorListener
		val first = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				events.add("first.requested")
			}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				events.add("first.acted")
			}
		}
		second = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				events.add("second.requested")
			}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				events.add("second.acted")
			}
		}
		val handler = object : SignalHandler by mock<SignalHandler>(autofill) {
			override fun requestActingAfter(actor: Actor, delay: Long, data: ActorData) {
				events.add("handler.requested")
				actor.addActorListener(second)
			}
			override fun actingDone(actor: Actor, data: ActorData?) {
				events.add("handler.done")
			}
		}

		actor.addActorListener(first)
		actor.requestActingAfter(handler, 0L, data)
		kotlin.test.assertEquals(listOf("handler.requested", "first.requested", "second.requested"), events)

		// Removing all listeners and receiving a late actingVisualized must restore registration (base ActorSupport semantics)
		actor.removeActorListener(first)
		actor.removeActorListener(second)
		kotlin.test.assertFalse(actor.isBreakpoint)
		actor.actingVisualized(handler, first, data)
		kotlin.test.assertTrue(actor.isBreakpoint)
		kotlin.test.assertTrue(events.contains("handler.done"))
	}

	@Test
	fun shouldPreservePendingStateWhenAddingSecondListenerMidAction() {
		var doneCount = 0
		val actor = ActorImpl()
		val data: ActorData = mock()
		val handler = object : SignalHandler by mock<SignalHandler>(autofill) {
			override fun actingDone(actor: Actor, data: ActorData?) {
				doneCount++
			}
		}
		val first = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
		}
		val second = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
		}

		actor.addActorListener(first)
		actor.notifyActed(handler, data)
		actor.addActorListener(second)
		actor.actingVisualized(handler, second, data)
		kotlin.test.assertEquals(0, doneCount, "first listener is still pending")
		actor.actingVisualized(handler, first, data)
		kotlin.test.assertEquals(1, doneCount, "all listeners visualized")
	}
}
