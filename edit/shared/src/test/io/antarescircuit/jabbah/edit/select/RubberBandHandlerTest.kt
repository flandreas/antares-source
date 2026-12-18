package io.antarescircuit.jabbah.edit.select

import kotlin.test.BeforeTest
import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.Modifier
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RubberBandHandlerTest : AbstractRubberBandHandlerTest() {

	@BeforeTest
	override fun setup() {
		super.setup()
		setTimer(null)
	}

	@Test
	fun shouldSelectIfFullyContained() {
		fullyEncloseRectangle()
		assertTrue(editor.view.selectionManager.isSelected(rectangle))
	}

	@Test
	fun shouldNotSelectIfNotContained() {
		notEncloseRectangle()
		assertFalse(editor.view.selectionManager.isSelected(rectangle))
	}

	@Test
	fun shouldChangeTargetStrategyWithAltKey() {
		partiallyEncloseRectangle()
		assertFalse(editor.view.selectionManager.isSelected(rectangle))

		driver.dragMouseTo(16, 16, Modifier.Alt.mask)
		assertTrue(editor.view.selectionManager.isSelected(rectangle))
	}

	@Test
	fun shouldCancelWithEscape() {
		fullyEncloseRectangle()
		driver.pressKey(KeyEvent.VK_ESCAPE)
		assertFalse(editor.view.selectionManager.isSelected(rectangle))

		driver.dragMouseTo(120, 120)
		driver.releaseMouseAt(120, 120)
		assertFalse(editor.view.selectionManager.isSelected(rectangle))
	}
}
