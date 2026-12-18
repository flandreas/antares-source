package io.antarescircuit.antares.model.input

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.Bit.False
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.DigitalSignalFactory.allOf
import io.antarescircuit.antares.model.signal.DigitalSignalFactory.of
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import dev.mokkery.mock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DipSwitchTest {

	private val signalHandler: SignalHandler = mock(MockMode.autofill)

	init {
		AntaresTestRule.configure()
		every { signalHandler.systemSpeedCategory } returns CurrentSystemSpeedCategory(SystemSpeed())
	}

	@Test
	fun shouldDelayChangeInSetBit() {
		val dipSwitch = DipSwitch()
		dipSwitch.executionInitialize(signalHandler)
		dipSwitch.setBit(0, Bit.True, signalHandler)
		assertFalse(dipSwitch.enabled)
		assertEquals(allOf(BW_4, False), dipSwitch.signal)

		dipSwitch.act(signalHandler, dipSwitch.createActorData(null))
		assertTrue(dipSwitch.enabled)
		assertEquals(of(BW_4, 1), dipSwitch.signal)
	}

	@Test
	fun shouldDelayChangeInSetValue() {
		val dipSwitch = DipSwitch()
		dipSwitch.executionInitialize(signalHandler)
		dipSwitch.setValue(of(BW_4, 3), signalHandler)
		assertFalse(dipSwitch.enabled)
		assertEquals(allOf(BW_4, False), dipSwitch.signal)

		dipSwitch.act(signalHandler, dipSwitch.createActorData(null))
		assertTrue(dipSwitch.enabled)
		assertEquals(of(BW_4, 3), dipSwitch.signal)
	}
}