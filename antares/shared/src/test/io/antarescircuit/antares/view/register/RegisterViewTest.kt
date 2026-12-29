package io.antarescircuit.antares.view.register

import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import io.antarescircuit.jabbah.graphics.Graphics2DMockBuilder
import kotlin.test.Test
import kotlin.test.assertEquals

class RegisterViewTest {

    @Test
    fun shouldDisplayStoredAndClearedDigitsWhileOutputIsDisabled() {
        AntaresTestRule.configure()
        val view = RegisterView()
        val handler = mock<SignalHandler>(MockMode.autofill)
        val graphics = Graphics2DMockBuilder().build()
        val app = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED)), ApplicationMode.EXECUTE)
        val digits = mutableListOf<String>()
        every { graphics.drawString(any(), any(), any()) } calls {
            val text = it.args[0] as String
            // Exclude the bit width labels on the data ports.
            if (text in listOf("0", "2", "4")) digits.add(text)
        }

        fun displayedDigits(): List<String> {
            digits.clear()
            view.draw(DrawContext(graphics, appContext = app))
            return digits.sorted()
        }

        try {
            view.useOutputEnable = true
            with(view.model) {
                executionInitialize(handler)
                outputEnable.setIncomingSignal(DigitalSignalFactory.of(true), handler)
                writeEnable.setIncomingSignal(DigitalSignalFactory.of(false), handler)
                clear.setIncomingSignal(DigitalSignalFactory.of(false), handler)
                dataInput.setIncomingSignal(DigitalSignalFactory.of(bitWidth, 0x42L), handler)
                clock.setIncomingSignal(DigitalSignalFactory.of(true), handler)
                act(handler, createActorData(clock))
                assertEquals(DigitalSignalFactory.undefined(bitWidth), dataOutput.getOutgoingSignal())
                assertEquals(listOf("2", "4"), displayedDigits())

                clear.setIncomingSignal(DigitalSignalFactory.of(true), handler)
                act(handler, createActorData(clear))
                assertEquals(DigitalSignalFactory.undefined(bitWidth), dataOutput.getOutgoingSignal())
                assertEquals(DigitalSignalFactory.falseValue(bitWidth), storedValue)
                assertEquals(listOf("0", "0"), displayedDigits())
            }
        } finally {
            view.dispose()
        }
    }
}
