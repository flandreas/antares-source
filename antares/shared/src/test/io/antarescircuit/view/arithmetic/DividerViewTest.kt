package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.DECIMAL
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.SIGNED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DividerViewTest {

    private fun DividerView.visiblePins() = getPortViews().filter { it.visible }.map { it.port.name }

    @Test
    fun shouldRestoreMirroredDividerAndOptionalHighInput() {
        AntaresTestRule.configure()
        val original = DividerView()
        try {
            assertEquals(listOf("A", "B", "Q", "R"), original.visiblePins())
            assertEquals(DECIMAL, original.model.quotient.signalRepresentation)
            original.bitWidth = BitWidth.BW_12
            original.signedOperation = true
            original.isHorizontallyMirrored = true
            original.isVerticallyMirrored = true
            original.useHighDividend = true
            val restored = original.doClone() as DividerView
            try {
                assertTrue(restored.useHighDividend && restored.signedOperation)
                assertEquals(listOf("A", "B", "HI", "Q", "R"), restored.visiblePins())
                assertEquals(BitWidth.BW_12, restored.model.highDividend.bitWidth)
                assertEquals(SIGNED, restored.model.quotient.signalRepresentation)
                assertEquals(SIGNED, restored.model.remainder.signalRepresentation)
                assertEquals(
                    original.getPortConnectionPoint(original.model.highDividend),
                    restored.getPortConnectionPoint(restored.model.highDividend),
                )
                restored.useHighDividend = false
                assertEquals(listOf("A", "B", "Q", "R"), restored.visiblePins())
            } finally {
                restored.dispose()
            }
        } finally {
            original.dispose()
        }
    }
}
