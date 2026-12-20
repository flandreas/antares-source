package io.antarescircuit.antares.view.codec

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class PriorityEncoderViewTest {

    @Test
    fun shouldKeepEnableCenteredOnTheChosenSideAfterResizingAndCloning() {
        AntaresTestRule.configure()
        val view = PriorityEncoderView()
        try {
            val pin = view.getPortView(view.model.enable)!!
            assertEquals(false, pin.visible)
            view.useEnablePort = true
            assertEquals(Direction.SOUTH, pin.direction)
            assertEquals(view.bounds.maxY, pin.location.y)
            view.enableDirection = Direction.NORTH
            view.inputBitsCount = PortCount.THIRTEEN
            view.combineInputBits = true
            view.enableLogic = Logic.NEGATIVE
            val copy = StorableCloner.clone(view)
            try {
                assertEquals(Logic.NEGATIVE, copy.enableLogic)
                assertEquals(13, copy.model.inputPorts.single().bitWidth.width)
                val north = copy.getPortView(copy.model.enable)!!
                assertEquals(true, north.visible)
                copy.useEnablePort = false
                assertEquals(false, north.visible)
                copy.useEnablePort = true
                assertEquals(true, north.visible)
                assertEquals(true, copy.model.output.canBeUndefined)
                assertEquals(Direction.NORTH, north.direction)
                assertEquals(Point2D(copy.bounds.minX + copy.width / 2, copy.bounds.minY), north.location)
            } finally {
                copy.dispose()
            }
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldCenterPinsAroundTheSymbolAndSnapAtO() {
        AntaresTestRule.configure()
        val view = PriorityEncoderView()
        try {
            with(view) {
                for (bits in 1..16) {
                    inputBitsCount = PortCount.of(bits)
                    for (combined in listOf(false, true)) {
                        combineInputBits = combined
                        val inputs = model.inputPorts.map { getPortView(it)!! }
                        val output = getPortView(model.output)!!
                        val valid = getPortView(model.valid)!!
                        assertEquals(10 * Look.SCALE, widthInt)
                        assertSame(output, snappableX.first())
                        assertEquals(Point2D.ZERO, output.unconnectedConnectionPoint)
                        assertEquals(Direction.EAST, output.direction)
                        assertEquals(Direction.EAST, valid.direction)
                        val center = bounds.minY + height / 2
                        assertEquals(center, valid.location.y / 2)
                        inputs.zip(inputs.reversed()).forEach { (a, b) ->
                            assertEquals(Direction.WEST, a.direction)
                            assertEquals(center, (a.location.y + b.location.y) / 2)
                        }
                        assertEquals(inputs.size + 3, getPortViews().size)
                    }
                }
            }
        } finally {
            view.dispose()
        }
    }
}
