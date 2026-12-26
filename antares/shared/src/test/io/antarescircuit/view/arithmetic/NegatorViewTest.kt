package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.jabbah.base.geom.Point2D
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NegatorViewTest {

    @Test
    fun shouldRestoreWidthAndMirroredPins() {
        AntaresTestRule.configure()
        val view = NegatorView()
        try {
            assertEquals(BitWidth.BW_8, view.bitWidth)
            assertTrue(view.model.adjustBitWidth(view.model.output.portId, BitWidth.BW_12))
            view.isHorizontallyMirrored = true
            val restored = view.doClone() as NegatorView
            try {
                with(restored) {
                    assertEquals(BitWidth.BW_12, model.input.bitWidth)
                    assertEquals(BitWidth.BW_12, model.output.bitWidth)
                    assertEquals(listOf("Input", "Output"), getPortViews().map { it.port.name })
                    assertEquals(Point2D.ZERO, getPortConnectionPoint(model.input))
                    assertEquals(Point2D(-(2 * LENGTH + width), 0.0), getPortConnectionPoint(model.output))
                }
            } finally {
                restored.dispose()
            }
        } finally {
            view.dispose()
        }
    }
}
