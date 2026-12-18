package io.antarescircuit.antares.model.input

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.matcher.any
import dev.mokkery.verify
import dev.mokkery.every
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import dev.mokkery.mock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwitchTest {

	private val switch: Switch
	private val signalHandler: SignalHandler = mock(MockMode.autofill)

	init {
		AntaresTestRule.configure()
		every { signalHandler.systemSpeedCategory } returns CurrentSystemSpeedCategory(SystemSpeed())
		switch = Switch()
	}

	@Test
	fun shouldDelaySwitchOn() {
		switch.on(signalHandler)
		assertFalse(switch.isOn)
		assertFalse(switch.enabled)

		switch.act(signalHandler, switch.createActorData(null))
		assertTrue(switch.isOn)
		assertTrue(switch.enabled)
	}

	@Test
	fun shouldQueueToggleWhileChangeIsPending() {
		switch.toggle(signalHandler)
		// Toggled again before the first change was processed
		switch.toggle(signalHandler)
		switch.act(signalHandler, switch.createActorData(null))
		assertTrue(switch.isOn)
		switch.act(signalHandler, switch.createActorData(null))
		assertFalse(switch.isOn)
		assertTrue(switch.enabled)
	}

	@Test
	fun shouldDelaySwitchOff() {
		switch.on(signalHandler)
		switch.act(signalHandler, switch.createActorData(null))

		switch.off(signalHandler)
		assertTrue(switch.isOn)
		assertFalse(switch.enabled)
		switch.act(signalHandler, switch.createActorData(null))

		assertFalse(switch.isOn)
		assertTrue(switch.enabled)
	}

	@Test
	fun shouldKeepShortPressForInteractiveDelayAtSlowSpeed() {
		var time = 0L
		every { signalHandler.systemSpeedCategory } returns CurrentSystemSpeedCategory(SystemSpeed(10))
		every { signalHandler.executionTime } calls { time }
		val delay = switch.effectivePropagationDelay

		// The first change applies with the next wave
		switch.on(signalHandler)
		verify { signalHandler.requestActingAfter(switch, 1, any()) }
		// Released before the press was processed
		switch.off(signalHandler)
		time = 1
		switch.act(signalHandler, switch.createActorData(null))
		assertTrue(switch.isOn)
		// The release keeps the press for the interactive delay, so that the pulse isn't filtered downstream
		verify { signalHandler.requestActingAfter(switch, delay, any()) }
	}
}
