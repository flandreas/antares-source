package io.antarescircuit.antares.model.input

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.gate.CurrentDefaultPropagationDelay
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.every
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import dev.mokkery.mock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SwitchTest {

	private val switch: Switch
	private val signalHandler: SignalHandler = mock(MockMode.autofill)

	/** The simulated time, advanced by [process]. */
	private var time = 0L

	/** The delay of the pending request, `null` if none is pending. */
	private var requested: Long? = null

	/** The states the switch had, one per processed request. */
	private val states = mutableListOf<Boolean>()

	init {
		AntaresTestRule.configure()
		every { signalHandler.systemSpeedCategory } returns CurrentSystemSpeedCategory(SystemSpeed())
		every { signalHandler.executionTime } calls { time }
		val delay = Capture.slot<Long>()
		every { signalHandler.requestActingAfter(any(), capture(delay), any()) } calls { requested = delay.get() }
		switch = Switch()
	}

	private val interactiveDelay get() = switch.effectivePropagationDelay
	private val slowPulse get() = 2 * CurrentDefaultPropagationDelay.value.value

	private fun slow() {
		every { signalHandler.systemSpeedCategory } returns CurrentSystemSpeedCategory(SystemSpeed(10))
	}

	/** Lets the scheduler process the pending request at its time. */
	private fun process() {
		val delay = requested ?: return
		requested = null
		time += delay
		switch.act(signalHandler, switch.createActorData(null))
		states += switch.isOn
	}

	/** Processes all pending requests. */
	private fun processAll() {
		repeat(10) { process() }
		assertNull(requested, "Requests keep coming")
		assertTrue(switch.enabled)
	}

	/** A push button press and release. */
	private fun press() {
		switch.on(signalHandler)
		switch.off(signalHandler)
	}

	@Test
	fun shouldDelaySwitchOn() {
		switch.on(signalHandler)
		assertFalse(switch.isOn)
		assertFalse(switch.enabled)
		assertEquals(interactiveDelay, requested)

		process()
		assertTrue(switch.isOn)
		assertTrue(switch.enabled)
	}

	@Test
	fun shouldDelaySwitchOff() {
		switch.on(signalHandler)
		process()

		switch.off(signalHandler)
		assertTrue(switch.isOn)
		assertFalse(switch.enabled)
		process()

		assertFalse(switch.isOn)
		assertTrue(switch.enabled)
	}

	@Test
	fun shouldPulseOnShortPressAtEverySpeed() {
		press()
		processAll()
		assertEquals(listOf(true, false), states)

		slow()
		states.clear()
		time += interactiveDelay
		press()
		val start = time
		process()
		// At Slow, the press applies with the next wave, and the release keeps it for a pulse the gates pass
		assertEquals(start + 1, time)
		process()
		assertEquals(slowPulse, time - start - 1)
		assertEquals(listOf(true, false), states)
	}

	@Test
	fun shouldEndOffAfterTwoQuickPresses() {
		press()
		process()
		// The first press is applied, its release is pending
		press()
		processAll()
		assertEquals(listOf(true, false, true, false), states)
	}

	@Test
	fun shouldEndInStateOfQueuedToggles() {
		slow()
		repeat(3) { switch.toggle(signalHandler) }
		processAll()
		assertEquals(listOf(true, false, true), states)
	}

	@Test
	fun shouldApplySeparateClickWithNextWaveAtSlowSpeed() {
		slow()
		switch.toggle(signalHandler)
		process()
		// Much later in simulated time, but at Slow possibly only seconds
		time += slowPulse
		switch.toggle(signalHandler)
		assertEquals(1, requested)
	}

	@Test
	fun shouldKeepShortPressAtSlowSpeed() {
		slow()
		switch.on(signalHandler)
		process()
		// Released after a few nanoseconds of simulated time
		time += 5
		switch.off(signalHandler)
		assertEquals(slowPulse - 5, requested)
	}

	@Test
	fun shouldKeepMinimumOnTime() {
		switch.minOnTime = 5000
		// Released before the press was processed
		press()
		val start = time
		process()
		process()
		assertEquals(listOf(true, false), states)
		assertEquals(start + interactiveDelay + 5000, time)

		// Released after the press was applied
		switch.on(signalHandler)
		process()
		time += 1000
		switch.off(signalHandler)
		assertEquals(4000, requested)
		processAll()
		assertFalse(switch.isOn)
	}

	@Test
	fun shouldKeepMinimumOnTimeWhilePaused() {
		slow()
		switch.minOnTime = 100
		// Paused: nothing is processed while the button is pressed twice
		press()
		press()
		switch.toggle(signalHandler)
		processAll()
		assertEquals(listOf(true, false, true, false, true), states)
	}
}
