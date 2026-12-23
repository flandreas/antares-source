package io.antarescircuit.antares.view.codec

import dev.mokkery.answering.calls
import dev.mokkery.every
import dev.mokkery.matcher.any
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.TestCircuitBuilder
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
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DecoderViewTest {

    @Test
    fun shouldMirrorLabelAndPortsAcrossLayoutChangesAndCloning() {
        AntaresTestRule.configure()
        val view = DecoderView()
        val graphics = Graphics2DMockBuilder().build()
        val app = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed()))
        var labelPosition: Point2D? = null
        every { graphics.drawString("DEC", any(), any()) } calls {
            labelPosition = graphics.transform.transform(Point2D.ZERO)
        }

        fun checkLayout(decoder: DecoderView, enableSide: Direction) {
            val select = decoder.getPortView(decoder.model.selectPorts.first())!!
            assertEquals(Point2D.ZERO, select.unconnectedConnectionPoint)
            assertEquals(Direction.EAST, select.direction)
            val first = decoder.getPortView(decoder.model.outputPorts.first())!!
            assertEquals(Direction.WEST, first.direction)
            assertEquals(decoder.bounds.maxY - 2 * Look.SCALE, first.location.y)
            val enable = decoder.getPortView(decoder.model.enable)!!
            assertEquals(enableSide, decoder.enableDirection)
            assertEquals(enableSide, enable.direction)
            assertEquals(if (enableSide == Direction.NORTH) decoder.bounds.minY else decoder.bounds.maxY, enable.location.y)

            labelPosition = null
            decoder.draw(DrawContext(graphics, appContext = app))
            val position = checkNotNull(labelPosition).subtract(decoder.location)
            assertTrue(position.x in decoder.bounds.minX..decoder.bounds.maxX, position.toString())
            assertTrue(position.y in (decoder.bounds.maxY - 4 * Look.SCALE)..decoder.bounds.maxY, position.toString())
        }

        try {
            view.location = Point2D(80, 120)
            view.isHorizontallyMirrored = true
            view.isVerticallyMirrored = true
            checkLayout(view, Direction.NORTH)
            view.useEnablePort = true
            view.selectorBitsCount = PortCount.THREE
            view.combineSelectBits = true
            checkLayout(view, Direction.NORTH)
            view.selectorBitsCount = PortCount.ONE
            checkLayout(view, Direction.NORTH)
            view.enableDirection = Direction.SOUTH
            val copy = StorableCloner.clone(view)
            try {
                checkLayout(copy, Direction.SOUTH)
                copy.isVerticallyMirrored = false
                copy.isHorizontallyMirrored = false
                assertEquals(Direction.NORTH, copy.enableDirection)
                assertEquals(Direction.WEST, copy.getPortView(copy.model.selectPorts.first())!!.direction)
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
        val view = DecoderView()
        try {
            val pin = view.getPortView(view.model.enable)!!
            assertEquals(false, pin.visible)
            view.useEnablePort = true
            assertEquals(Direction.SOUTH, pin.direction)
            assertEquals(view.bounds.maxY, pin.location.y)
            view.enableDirection = Direction.NORTH
            view.selectorBitsCount = PortCount.ONE
            view.combineSelectBits = true
            val copy = StorableCloner.clone(view)
            try {
                val north = copy.getPortView(copy.model.enable)!!
                assertEquals(true, north.visible)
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
    fun shouldMoveConnectedWireWhenEnablePolarityChanges() {
        AntaresTestRule.configure()
        val builder = TestCircuitBuilder("decoder")
        val view = builder.addVerticeView(DecoderView())
        val input = builder.addInput().apply { location = Point2D(-140, 210) }
        view.useEnablePort = true
        val enable = view.model.enable
        view.enableLogic = Logic.NEGATIVE
        val wire = builder.connect(input, view, enable)
        val graph = builder.build()
        try {
            val inverted = view.getPortConnectionPoint(enable)
            assertEquals(inverted, wire.destinationEndpointView.location)
            view.enableLogic = Logic.POSITIVE
            assertNotEquals(inverted, view.getPortConnectionPoint(enable))
            assertEquals(view.getPortConnectionPoint(enable), wire.destinationEndpointView.location)
            assertEquals("EN", enable.name)
            view.enableLogic = Logic.NEGATIVE
            assertEquals(inverted, wire.destinationEndpointView.location)
            assertEquals("!(EN)", enable.name)
            view.enableDirection = Direction.NORTH
            assertEquals(view.getPortConnectionPoint(enable), wire.destinationEndpointView.location)
            view.enableDirection = Direction.SOUTH
            assertEquals(inverted, wire.destinationEndpointView.location)
        } finally {
            graph.dispose()
        }
    }

    @Test
    fun shouldKeepSelectPinsCenteredAndTheFirstAtTheOrigin() {
        AntaresTestRule.configure()
        val view = DecoderView()
        try {
            with(view) {
                for (bits in 1..6) {
                    selectorBitsCount = PortCount.of(bits)
                    val spacing = if (bits <= 2) 4 else 2
                    for (combined in listOf(false, true)) {
                        combineSelectBits = combined
                        val inputs = model.selectPorts.map { getPortView(it)!! }
                        val outputs = model.outputPorts.map { getPortView(it)!!.unconnectedConnectionPoint }
                        assertEquals(10 * Look.SCALE, widthInt)
                        assertSame(inputs.first(), snappableX.first())
                        assertEquals(Point2D.ZERO, inputs.first().unconnectedConnectionPoint)
                        val center = bounds.minY + height / 2
                        assertEquals(center, inputs.last().unconnectedConnectionPoint.y / 2)
                        assertEquals(center, (outputs.first().y + outputs.last().y) / 2)
                        outputs.zipWithNext { a, b -> assertEquals(spacing * Look.SCALE, b.yInt - a.yInt) }
                        assertEquals(inputs.size + outputs.size + 1, getPortViews().size)
                    }
                }
                useEnablePort = false
                assertEquals(false, getPortView(model.enable)!!.visible)
            }
        } finally {
            view.dispose()
        }
    }
}
