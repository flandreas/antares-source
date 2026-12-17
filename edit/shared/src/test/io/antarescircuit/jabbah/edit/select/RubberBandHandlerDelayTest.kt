package io.antarescircuit.jabbah.edit.select

import kotlin.test.BeforeTest
import io.antarescircuit.jabbah.base.time.ControlledTimeService
import io.antarescircuit.jabbah.base.time.ControlledTimer
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tests delaying containment checks using a timer.*/
class RubberBandHandlerDelayTest : AbstractRubberBandHandlerTest() {

	private val timeService = ControlledTimeService()
	private lateinit var timer: ControlledTimer

	@BeforeTest

	override fun setup() {
		super.setup()
		timer = ControlledTimer(timeService)
		setTimer(timer)
	}

	@Test
	fun shouldDelayContainsCheck() {
		fullyEncloseRectangle()
		assertFalse(editor.view.selectionManager.isSelected(rectangle))

		timeService.setTimeMillis(timer.interval.toLong())
		assertTrue(editor.view.selectionManager.isSelected(rectangle))
	}
}