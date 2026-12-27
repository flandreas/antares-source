package io.antarescircuit.antares.view.codec

import dev.mokkery.answering.calls
import dev.mokkery.every
import dev.mokkery.matcher.any
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graphics.Graphics2DMockBuilder
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PriorityEncoderViewTest {

    @Test
    fun shouldKeepMirroredPortsWhenResizingCombiningAndCloning() {
        AntaresTestRule.configure()
        val view = PriorityEncoderView()
        val graphics = Graphics2DMockBuilder().build()
        val app = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed()))
        var labelPosition: Point2D? = null
        every { graphics.drawString("PRI", any(), any()) } calls {
            labelPosition = graphics.transform.transform(Point2D.ZERO)
        }

        fun checkLayout(encoder: PriorityEncoderView, side: Direction) = with(encoder) {
            val output = getPortView(model.output)!!
            assertEquals(Direction.WEST, output.direction)
            assertEquals(Point2D.ZERO, output.unconnectedConnectionPoint)
            assertEquals(output.location.x, bounds.minX)
            assertEquals(-2.0 * Look.SCALE, bounds.centerY)
            for (input in model.inputPorts) {
                val port = getPortView(input)!!
                assertEquals(Direction.EAST, port.direction)
                assertEquals(bounds.maxX, port.location.x)
            }
            val enable = getPortView(model.enable)!!
            assertEquals(side, enableDirection)
            assertEquals(side, enable.direction)
            assertEquals(if (side == Direction.NORTH) bounds.minY else bounds.maxY, enable.location.y)

            labelPosition = null
            encoder.draw(DrawContext(graphics, appContext = app))
            val position = checkNotNull(labelPosition).subtract(encoder.location)
            assertTrue(position.x in encoder.bounds.minX..encoder.bounds.maxX, position.toString())
            assertTrue(position.y in (encoder.bounds.maxY - 4 * Look.SCALE)..encoder.bounds.maxY, position.toString())
        }

        try {
            view.location = Point2D(80, 120)
            view.useEnablePort = true
            view.isHorizontallyMirrored = true
            view.isVerticallyMirrored = true
            checkLayout(view, Direction.NORTH)
            view.inputBitsCount = PortCount.THIRTEEN
            checkLayout(view, Direction.NORTH)
            view.enableDirection = Direction.SOUTH
            view.combineInputBits = true
            checkLayout(view, Direction.SOUTH)
            val copy = StorableCloner.clone(view)
            try {
                checkLayout(copy, Direction.SOUTH)
            } finally {
                copy.dispose()
            }
        } finally {
            view.dispose()
        }
    }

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
