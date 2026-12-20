package io.antarescircuit.antares.view.codec

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class DecoderViewTest {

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
