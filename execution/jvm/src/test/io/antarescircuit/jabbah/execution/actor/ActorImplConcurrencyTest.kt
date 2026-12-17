package io.antarescircuit.jabbah.execution.actor

import dev.mokkery.MockMode.autofill
import dev.mokkery.mock
import io.antarescircuit.jabbah.execution.ExecutionTestRule
import io.antarescircuit.jabbah.execution.SignalHandler
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ActorImplConcurrencyTest {

	@BeforeTest
	fun setup() {
		ExecutionTestRule.configure()
	}

	@Test
	fun shouldNeverCallActingDoneImmediatelyDuringConcurrentListenerPromotion() {
		val prematureDone = AtomicInteger(0)
		val data: ActorData = mock()
		val passiveHandler = object : SignalHandler by mock<SignalHandler>(autofill) {
			override fun actingDone(actor: Actor, data: ActorData?) {
				prematureDone.incrementAndGet()
			}
		}
		val activeListener1 = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
		}
		val activeListener2 = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {}
		}

		val currentActor = AtomicReference(ActorImpl().also { it.addActorListener(activeListener1) })
		val done = AtomicBoolean(false)
		val start = CountDownLatch(1)

		val dispatcher = thread {
			start.await()
			while (!done.get()) {
				currentActor.get().notifyActed(passiveHandler, data)
				if (prematureDone.get() > 0) break
			}
		}
		val promoter = thread {
			start.await()
			for (i in 0 until 200_000) {
				if (prematureDone.get() > 0) break
				val next = ActorImpl().also { it.addActorListener(activeListener1) }
				currentActor.set(next)
				next.addActorListener(activeListener2)
			}
			done.set(true)
		}

		start.countDown()
		promoter.join()
		dispatcher.join()

		assertEquals(0, prematureDone.get(), "Concurrent promotion from single to multiple listeners must never drop active listeners")
	}
}
