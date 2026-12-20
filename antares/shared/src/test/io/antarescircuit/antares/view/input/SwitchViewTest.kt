package io.antarescircuit.antares.view.input

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.jabbah.base.event.*
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.DrawingViewMockBuilder
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.ActorInteractionContext
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.VerticeLabelPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwitchViewTest {

	private val switchView: SwitchView
	private val signalHandler: SignalHandler = mock(MockMode.autofill)

	init {
		AntaresTestRule.configure()
		switchView = SwitchView()
	}

    @Test
    fun shouldUseButtonWidthOnlyForInternalLabels() {
        val size = switchView.width
        val right = switchView.x + size
        switchView.buttonWidth = 37
        assertEquals(size, switchView.width)
        switchView.labelPosition = VerticeLabelPosition.INTERNAL
        assertEquals(37.0, switchView.width)
        switchView.name = "Hydraulic pressure warning"
        assertEquals(37.0, switchView.width)
        assertEquals(right, switchView.x + switchView.width)
        assertEquals(switchView.bounds.center, switchView.label.location)
        for (position in listOf(VerticeLabelPosition.HIDE, VerticeLabelPosition.EXTERNAL)) {
            switchView.labelPosition = position
            assertEquals(size, switchView.width)
            switchView.labelPosition = VerticeLabelPosition.INTERNAL
            assertEquals(37.0, switchView.width)
        }
        switchView.buttonWidth = 0
        assertNull(switchView.buttonWidth)
        assertTrue(switchView.width > 37)
    }

	@Test
	fun shouldConsumeKeyEventForName() {
		val keyEvent = keyEvent('A'.code)
		val context = contextFor(keyEvent = keyEvent)
		switchView.name = "A"
		switchView.getActorInteractionHandler(context).keyPressed(context)

		verify { keyEvent.consumeEvent() }
	}

	@Test
	fun shouldNotConsumeKeyEventForOtherName() {
		val keyEvent = keyEvent('B'.code)
		val context = contextFor(keyEvent = keyEvent)
		switchView.name = "A"
		switchView.getActorInteractionHandler(context).keyPressed(context)

		verify(exactly(0)) { keyEvent.consumeEvent() }
	}

	@Test
	fun shouldToggleWithMousePress() {
		switchView.toggle = false
		pressMouseButton()

		// State change is deferred
		assertFalse(switchView.model.isOn)

		act()
		assertTrue(switchView.model.isOn)
	}

	@Test
	fun shouldNotToggle() {
		switchView.toggle = false
		pressMouseButton()
		assertFalse(switchView.model.isOn)
		assertFalse(switchView.model.enabled)
		act()
		assertTrue(switchView.model.isOn)
		assertTrue(switchView.model.enabled)

		releaseMouseButton()
		assertTrue(switchView.model.isOn)
		assertFalse(switchView.model.enabled)
		act()
		assertFalse(switchView.model.isOn)
		assertTrue(switchView.model.enabled)
	}

	@Test
	fun shouldNotForgetReleaseWhenNotToggling() {
		switchView.toggle = false
		pressMouseButton()
		// No act
		releaseMouseButton()
		act()
		act()
		assertFalse(switchView.model.isOn)
		assertTrue(switchView.model.enabled)
	}

	@Test
	fun shouldNotToggleWithReleaseWithoutPrecedingPress() {
		switchView.toggle = false
		pressMouseButton()

		assertFalse(switchView.model.isOn)
	}

	@Test
	fun shouldNotToggleWithRightMouseButton() {
		switchView.toggle = false
		pressMouseButton(Button.BUTTON3)

		assertFalse(switchView.model.isOn)
	}

	private fun pressMouseButton(button: Button = Button.BUTTON1) {
		val event = MouseEventImpl(MouseEventType.PRESSED, button = button)
		val context = contextFor(mouseEvent = event)
		switchView.getActorInteractionHandler(context).mousePressed(context)
	}

	private fun releaseMouseButton(button: Button = Button.BUTTON1) {
		val event = MouseEventImpl(MouseEventType.RELEASED, button = button)
		val context = contextFor(mouseEvent = event)
		switchView.getActorInteractionHandler(context).mouseReleased(context)
	}

	private fun act() {
		switchView.model.act(signalHandler, switchView.model.createActorData(null))
	}

	private fun keyEvent(key: Int): KeyEvent {
		val keyEvent: KeyEvent = mock(MockMode.autofill)
		every { keyEvent.key } returns key
		every { keyEvent.modifiers } returns 0
		return keyEvent
	}

	private fun contextFor(mouseEvent: MouseEvent? = null, keyEvent: KeyEvent? = null): ActorInteractionContext {
		return ActorInteractionContext(
			signalHandler = mock(MockMode.autofill),
			view = DrawingViewMockBuilder().build<GraphElementView<*>, GraphView>(),
			mouseEvent = mouseEvent,
			keyEvent = keyEvent,
			x = 0.0,
			y = 0.0)
	}
}