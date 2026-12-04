package io.antarescircuit.jabbah.draw.ui

import io.antarescircuit.jabbah.animation.AnimationTask
import io.antarescircuit.jabbah.animation.AnimationTaskAdapter
import io.antarescircuit.jabbah.animation.AnimationModule
import io.antarescircuit.jabbah.animation.DoubleRange
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.ui.SystemUiJvm
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue

class AnimationDispatchTest {

	@Test
	fun shouldDispatchAnimationsCreatedBeforeUiInstallationOnTheEventThread() {
		val previousInvoker = System.invoker
		val previousFactory = System.timerFactory
		val previousBrowser = System.browser
		val previousMessageHandler = System.messageHandler
		// Initialize the shared UI animator before installing the Swing timer factory.
		val animator = AnimationModule.constantSpeedAnimator
		val ended = CountDownLatch(1)
		val animated = AtomicBoolean()
		val dispatched = AtomicBoolean()
		val callbacksOnEventThread = AtomicBoolean(true)
		try {
			SystemUiJvm.install()
			val uiInvoker = System.invoker
			System.invoker = {
				dispatched.set(true)
				uiInvoker(it)
			}
			SwingUtilities.invokeAndWait {
				val task = animator.schedule(
					Any(),
					{
						animated.set(true)
						if (!SwingUtilities.isEventDispatchThread()) callbacksOnEventThread.set(false)
					},
					DoubleRange(1.0, 0.0),
					40.0,
					false,
				)
				task.addListener(object : AnimationTaskAdapter() {
					override fun ended(task: AnimationTask, canceled: Boolean) {
						if (!SwingUtilities.isEventDispatchThread()) callbacksOnEventThread.set(false)
						ended.countDown()
					}
				})
				task.start()
			}
			assertTrue(ended.await(5, SECONDS), "Animation must finish without blocking the event thread")
			assertTrue(animated.get())
			assertTrue(dispatched.get(), "The shared animator must use the current dispatcher regardless of its timer")
			assertTrue(callbacksOnEventThread.get(), "Animation updates and completion must run on the event thread")
		} finally {
			SwingUtilities.invokeAndWait { animator.cancelAllTasks() }
			System.invoker = previousInvoker
			System.timerFactory = previousFactory
			System.browser = previousBrowser
			System.messageHandler = previousMessageHandler
		}
	}
}
