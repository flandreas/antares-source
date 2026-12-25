package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComparatorViewTest {

    @Test
    fun shouldRestoreSignedComparatorWithMirroredPins() {
        AntaresTestRule.configure()
        val view = ComparatorView()
        try {
            view.signedOperation = true
            assertTrue(view.model.adjustBitWidth(view.model.inputB.portId, BitWidth.BW_12))
            view.isHorizontallyMirrored = true
            view.isVerticallyMirrored = true
            val restored = view.doClone() as ComparatorView
            try {
                assertTrue(restored.signedOperation)
                assertEquals(BitWidth.BW_12, restored.model.inputA.bitWidth)
                assertEquals(BitWidth.BW_12, restored.model.inputB.bitWidth)
                assertEquals(listOf("A", "B", ">", "=", "<"), restored.getPortViews().map { it.port.name })
                val x = -(2 * LENGTH + restored.width)
                val y = -4.0 * Look.SCALE
                with(restored) {
                    assertEquals(Point2D.ZERO, getPortConnectionPoint(model.inputA))
                    assertEquals(Point2D(0.0, y), getPortConnectionPoint(model.inputB))
                    assertEquals(Point2D(x, 0.0), getPortConnectionPoint(model.outputGreater))
                    assertEquals(Point2D(x, y), getPortConnectionPoint(model.outputEqual))
                    assertEquals(Point2D(x, 2 * y), getPortConnectionPoint(model.outputSmaller))
                }
            } finally {
                restored.dispose()
            }
        } finally {
            view.dispose()
        }
    }
}
