package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import kotlin.test.Test
import kotlin.test.assertEquals

class AdderViewTest {

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldPlaceAndMirrorPinsAroundInputA() {
        val view = AdderView()
        try {
            val unit = Look.SCALE.toDouble()
            assertEquals(8 * unit, view.width)
            assertEquals(12 * unit, view.height)
            fun checkPins(x: Double, y: Double) = with(view) {
                assertEquals(Point2D.ZERO, getPortConnectionPoint(model.inputA))
                assertEquals(Point2D(0.0, y / 2), getPortConnectionPoint(model.inputB))
                assertEquals(Point2D(0.0, y), getPortConnectionPoint(model.carryIn))
                assertEquals(Point2D(x, 0.0), getPortConnectionPoint(model.sum))
                assertEquals(Point2D(x, y), getPortConnectionPoint(model.carryOut))
            }
            val span = 2 * LENGTH + view.width
            checkPins(span, 8 * unit)
            view.isHorizontallyMirrored = true
            view.isVerticallyMirrored = true
            view.bitWidth = BitWidth.BW_12
            checkPins(-span, -8 * unit)
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldRestoreAdderAndBitWidth() {
        val original = AdderView()
        original.bitWidth = BitWidth.BW_12
        original.isVerticallyMirrored = true
        original.isHorizontallyMirrored = true
        val restored = original.doClone() as AdderView
        try {
            assertEquals(
                original.getPortConnectionPoint(original.model.carryOut),
                restored.getPortConnectionPoint(restored.model.carryOut),
            )
            assertEquals(BitWidth.BW_12, restored.bitWidth)
            assertEquals(restored.bitWidth, restored.model.sum.bitWidth)
            assertEquals(BitWidth.BW_1, restored.model.carryOut.bitWidth)
        } finally {
            original.dispose()
            restored.dispose()
        }
    }
}
