package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.DECIMAL
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.SIGNED
import io.antarescircuit.model.arithmetic.ShiftMode
import io.antarescircuit.model.arithmetic.ShiftDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShifterViewTest {

    private fun ShifterView.visiblePins() = getPortViews().filter { it.visible }.map { it.port.name }

    @Test
    fun shouldRestoreMirroredShifterAndOptionalDirectionInput() {
        AntaresTestRule.configure()
        val original = ShifterView()
        try {
            assertEquals(listOf("I", "W", "O"), original.visiblePins())
            assertEquals(DECIMAL, original.model.resultPort.signalRepresentation)
            original.bitWidth = BitWidth.BW_12
            original.mode = ShiftMode.ARITHMETIC
            original.shiftDirection = ShiftDirection.RIGHT
            original.isHorizontallyMirrored = true
            original.isVerticallyMirrored = true
            original.dynamicShiftDirection = true
            val restored = original.doClone() as ShifterView
            try {
                assertTrue(restored.dynamicShiftDirection)
                assertEquals(ShiftMode.ARITHMETIC, restored.mode)
                assertEquals(ShiftDirection.RIGHT, restored.shiftDirection)
                assertEquals(listOf("I", "W", "D", "O"), restored.visiblePins())
                assertEquals(BitWidth.BW_4, restored.model.inputB.bitWidth)
                assertEquals(SIGNED, restored.model.resultPort.signalRepresentation)
                assertEquals(
                    original.getPortConnectionPoint(original.model.directionInput),
                    restored.getPortConnectionPoint(restored.model.directionInput),
                )
                restored.dynamicShiftDirection = false
                assertEquals(listOf("I", "W", "O"), restored.visiblePins())
            } finally {
                restored.dispose()
            }
        } finally {
            original.dispose()
        }
    }
}
