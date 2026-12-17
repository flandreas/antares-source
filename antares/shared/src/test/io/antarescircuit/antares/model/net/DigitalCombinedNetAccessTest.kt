package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_1
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_2
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_4
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_5
import io.antarescircuit.antares.model.signal.BitWidth.Companion.BW_8
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.model.OutputPort
import dev.mokkery.mock
import kotlin.test.*

class DigitalCombinedNetAccessTest {

	private val port = mock<OutputPort<DigitalSignal>>()

	@Test
	fun shouldContainQuarterAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertTrue(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_1, 0)))
		assertTrue(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_1, 3)))

		val upperAccess = DigitalCombinedNetAccess(port, BW_4, 1)
		assertTrue(upperAccess.contains(DigitalCombinedNetAccess(port, BW_1, 4)))
		assertTrue(upperAccess.contains(DigitalCombinedNetAccess(port, BW_1, 7)))
	}

	@Test
	fun shouldContainHalfAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertTrue(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_2, 0)))
		assertTrue(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_2, 1)))
	}

	@Test
	fun shouldContainFullAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertTrue(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_4, 0)))
	}

	@Test
	fun shouldNotContainQuarterAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertFalse(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_1, 4)))

		val upperAccess = DigitalCombinedNetAccess(port, BW_4, 1)
		assertFalse(upperAccess.contains(DigitalCombinedNetAccess(port, BW_1, 3)))
		assertFalse(upperAccess.contains(DigitalCombinedNetAccess(port, BW_1, 8)))
	}

	@Test
	fun shouldNotContainHalfAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertFalse(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_2, 2)))
	}

	@Test
	fun shouldNotContainFullAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertFalse(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_4, 1)))
	}

	@Test
	fun shouldNotContainLargerAccess() {
		val lowerAccess = DigitalCombinedNetAccess(port, BW_4, 0)
		assertFalse(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_8, 0)))
		assertFalse(lowerAccess.contains(DigitalCombinedNetAccess(port, BW_8, 1)))
	}

	@Test
	fun shouldFormatParameterizedFiveBitDefinedWordViaGetSubword() {
		AntaresTestRule.configure()
		val handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
		val paramBw = BitWidthExpression("W", BW_5)
		val outPort = DigitalPortImpl.createOutput(Logic.POSITIVE, "P", paramBw)
		val definedWordAsBits = DigitalSignalFactory.ofBits(listOf(Bit.False, Bit.False, Bit.False, Bit.False, Bit.True))
		outPort.setOutgoingSignal(definedWordAsBits, handler)

		val access = DigitalCombinedNetAccess(outPort, paramBw, 0)
		assertEquals("10", access.assertedSignal!!.hexString)
	}
}