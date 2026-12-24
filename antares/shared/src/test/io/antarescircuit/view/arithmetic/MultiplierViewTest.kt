package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.SIGNED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MultiplierViewTest {

    init {
        AntaresTestRule.configure()
    }

    private fun MultiplierView.visiblePins() = getPortViews().filter { it.visible }.map { it.port.name }

    @Test
    fun shouldToggleCarryPinsIndependently() {
        val view = MultiplierView()
        try {
            assertEquals(listOf("A", "B", "P"), view.visiblePins())
            assertEquals(BitWidth.BW_16, view.model.product.bitWidth)
            view.useCarryIn = true
            assertEquals(listOf("A", "B", "CI", "P"), view.visiblePins())
            view.splitProduct = true
            assertEquals(listOf("A", "B", "CI", "P", "CO"), view.visiblePins())
            assertEquals(BitWidth.BW_8, view.model.product.bitWidth)
            view.useCarryIn = false
            assertEquals(listOf("A", "B", "P", "CO"), view.visiblePins())
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldRestoreMirroredMultiplierAndOptions() {
        val original = MultiplierView().apply {
            bitWidth = BitWidth.BW_12
            signedOperation = true
            useCarryIn = true
            splitProduct = true
            isHorizontallyMirrored = true
            isVerticallyMirrored = true
        }
        val restored = original.doClone() as MultiplierView
        try {
            assertTrue(restored.signedOperation && restored.useCarryIn && restored.splitProduct)
            assertEquals(original.visiblePins(), restored.visiblePins())
            assertEquals(BitWidth.BW_12, restored.model.product.bitWidth)
            assertEquals(
                original.getPortConnectionPoint(original.model.carryOut),
                restored.getPortConnectionPoint(restored.model.carryOut),
            )
            restored.splitProduct = false
            assertEquals(BitWidth.BW_24, restored.model.product.bitWidth)
            assertEquals(SIGNED, restored.model.product.signalRepresentation)
        } finally {
            original.dispose()
            restored.dispose()
        }
    }
}
