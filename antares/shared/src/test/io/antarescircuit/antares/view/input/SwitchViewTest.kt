package io.antarescircuit.antares.view.input

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.jabbah.base.event.*
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.DrawingViewMockBuilder
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.ActorInteractionContext
import dev.mokkery.MockMode
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwitchViewTest {

	private val switchView: SwitchView
	private val signalHandler: SignalHandler = mock(MockMode.autofill)

	init {
		AntaresTestRule.configure()
		every { signalHandler.systemSpeedCategory } returns CurrentSystemSpeedCategory(SystemSpeed())
		switchView = SwitchView()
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
	fun shouldPulseOnShortPress() {
		switchView.toggle = false
		pressMouseButton()
		// Released before the press was processed
		releaseMouseButton()
		act()
		assertTrue(switchView.model.isOn)
		act()
		assertFalse(switchView.model.isOn)
		assertTrue(switchView.model.enabled)
	}

	@Test
	fun shouldEndOffAfterTwoQuickPresses() {
		switchView.toggle = false
		pressMouseButton()
		releaseMouseButton()
		// The first press is applied, its release is pending
		act()
		pressMouseButton()
		releaseMouseButton()
		repeat(3) { act() }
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
			signalHandler = signalHandler,
			view = DrawingViewMockBuilder().build<GraphElementView<*>, GraphView>(),
			mouseEvent = mouseEvent,
			keyEvent = keyEvent,
			x = 0.0,
			y = 0.0)
	}
}