package io.antarescircuit.antares.view.signal

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.*
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.Font
import io.antarescircuit.jabbah.draw.graphics.Graphics2D
import io.antarescircuit.jabbah.draw.graphics.Stroke
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class NumberViewTest {

	init {
		AntaresTestRule.configure()
	}

	@Test
	fun shouldCreateBinaryDigits() {
		assertEquals(2, NumberView(BINARY, BitWidth.BW_2).digitCount)
		assertEquals(8, NumberView(BINARY, BitWidth.BW_8).digitCount)
	}

	@Test
	fun shouldCreateHexadecimalDigits() {
		assertEquals(1, NumberView(HEXADECIMAL, BitWidth.BW_2).digitCount)
		assertEquals(2, NumberView(HEXADECIMAL, BitWidth.BW_8).digitCount)
	}

	@Test
	fun shouldCreateDecimalDigits() {
		assertEquals(1, NumberView(DECIMAL, BitWidth.BW_1).digitCount)
		assertEquals(1, NumberView(DECIMAL, BitWidth.BW_2).digitCount)
		assertEquals(2, NumberView(DECIMAL, BitWidth.BW_4).digitCount)
		assertEquals(3, NumberView(DECIMAL, BitWidth.BW_8).digitCount)
	}

	@Test
	fun shouldRenderZeroLabelOnInitialFalseSignal() {
		val digitView = DigitView(BINARY, 0, 0.0, 0.0)
		digitView.setSignal(DigitalSignalFactory.of(false))

		val drawnStrings = mutableListOf<String>()
		val g = object : Graphics2D by mock<Graphics2D>(MockMode.autofill) {
			override var color: Color = Color.BLACK
			override var stroke: Stroke = Stroke(1.0f)
			override var font: Font = DigitView.FONT
			override fun drawString(s: String, x: Int, y: Int) {
				drawnStrings.add(s)
			}
		}
		digitView.draw(DrawContext(g))

		assertTrue(drawnStrings.contains("0"), "Expected initial false signal to draw '0', but drew: $drawnStrings")
	}
}