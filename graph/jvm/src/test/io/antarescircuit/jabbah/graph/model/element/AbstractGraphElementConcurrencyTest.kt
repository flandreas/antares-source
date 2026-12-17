package io.antarescircuit.jabbah.graph.model.element

import io.antarescircuit.jabbah.graph.model.GraphElementAdapter
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.jabbah.graph.model.GraphModelTestRule
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AbstractGraphElementConcurrencyTest {

	@BeforeTest
	fun setup() {
		GraphModelTestRule.configure()
	}

	@Test
	fun shouldNeverDropStateChangedEventDuringConcurrentListenerPromotion() {
		val dropped = AtomicInteger(0)
		var sawNotification = false
		val listener1 = object : GraphElementAdapter() {
			override fun stateChanged(e: GraphElementEvent) {
				sawNotification = true
			}
		}
		val listener2 = object : GraphElementAdapter() {
			override fun stateChanged(e: GraphElementEvent) {}
		}

		val currentElement = AtomicReference(TestElement().also { it.addGraphElementListener(listener1) })
		val done = AtomicBoolean(false)
		val start = CountDownLatch(1)

		val notifier = thread {
			start.await()
			while (!done.get()) {
				sawNotification = false
				currentElement.get().notifyStateChanged()
				if (!sawNotification) {
					dropped.incrementAndGet()
					break
				}
			}
		}
		val promoter = thread {
			start.await()
			for (i in 0 until 200_000) {
				if (dropped.get() > 0) break
				val next = TestElement().also { it.addGraphElementListener(listener1) }
				currentElement.set(next)
				next.addGraphElementListener(listener2)
			}
			done.set(true)
		}

		start.countDown()
		promoter.join()
		notifier.join()

		assertEquals(0, dropped.get(), "listener1 must receive every stateChanged event even during concurrent promotion to multiple listeners")
	}

	private class TestElement : AbstractGraphElement() {
		override val type: String get() = "TestElement"
		override val typeDesc: String? get() = null
	}
}
