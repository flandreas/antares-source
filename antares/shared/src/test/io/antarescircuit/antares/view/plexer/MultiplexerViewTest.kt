package io.antarescircuit.antares.view.plexer

import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.every
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.base.geom.Shape
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.graphics.Graphics2DMockBuilder
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class MultiplexerViewTest {

    init {
        AntaresTestRule.configure()
    }

    private val view = MultiplexerView()

    @AfterTest
    fun tearDown() {
        view.dispose()
    }

    @Test
    fun shouldDrawSelectedRouteOnlyWhenEnabledAndShowingNetState() {
        val handler = mock<SignalHandler>(MockMode.autofill)
        val graphics = Graphics2DMockBuilder().build()
        val app = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed()))
        val simulation = DrawContext(graphics, appContext = app.copy(mode = ApplicationMode.EXECUTE, isPausing = true))
        val input = view.getPortView(view.model.dataInputPorts[2])!!
        val output = view.getPortView(view.model.output)!!
        var routes = 0
        every { graphics.drawLine(input.locationX, input.locationY, output.locationX, output.locationY) } calls {
            routes++
        }
        with(view.model) {
            executionInitialize(handler)
            enable.setIncomingSignal(DigitalSignalFactory.of(false), handler)
            selector.setIncomingSignal(DigitalSignalFactory.of(selector.bitWidth, 2L), handler)
            executionStart(handler)
            act(handler, createActorData(null))
            view.draw(DrawContext(graphics, appContext = app))
            assertEquals(0, routes)
            view.draw(simulation)
            assertEquals(1, routes)
            enable.setIncomingSignal(DigitalSignalFactory.of(true), handler)
            act(handler, createActorData(enable))
            view.draw(simulation)
            assertEquals(1, routes)
        }
    }

    @Test
    fun shouldMirrorBodyAndPortsWhenResizingEitherPlexer() {
        val demux = DemultiplexerView()
        try {
            val graphics = Graphics2DMockBuilder().build()
            val app = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed()))
            val body = Capture.slot<Shape>()
            every { graphics.fill(capture(body)) } calls { }
            for (plex in listOf(view, demux)) {
                plex.location = Point2D(31, 46)
                plex.isHorizontallyMirrored = true
                plex.isVerticallyMirrored = true
                for (width in listOf(PortCount.TWO, PortCount.THREE, PortCount.ONE)) {
                    plex.selectorBitsCount = width
                    plex.draw(DrawContext(graphics, appContext = app))
                    assertEquals(Rectangle2D(plex.bounds), body.get().boundingBox)
                    assertEquals(plex === view, plex.bounds.minX > 0)
                    val selector = plex.getPortView(plex.model.selector)!!
                    assertEquals(Direction.NORTH, selector.direction)
                    assertEquals(plex.bounds.minY + Look.GRID, selector.location.y)
                    assertEquals(plex.bounds.minY + 2 * Look.GRID, plex.getPortView(plex.model.enable)!!.location.y)
                    assertEquals(plex.location, plex.getUnconnectedPortConnectionPoint(plex.model.commonPort))
                    val first = plex.getPortView(plex.model.branchPorts.first())!!
                    assertEquals(if (plex === view) Direction.EAST else Direction.WEST, first.direction)
                    assertEquals(plex.bounds.maxY - 4 * Look.GRID, first.location.y)
                    assertEquals(if (plex === view) plex.bounds.maxX else plex.bounds.minX, first.location.x)
                }
            }
        } finally {
            demux.dispose()
        }
    }

    @Test
    fun shouldSnapAtOutputAfterChangingSelectorWidth() {
        view.location = Point2D(31, 46)
        val output = view.getPortView(view.model.output)!!
        for (width in listOf(PortCount.TWO, PortCount.FOUR, PortCount.ONE)) {
            view.selectorBitsCount = width
            assertSame(output, view.snappableX.first())
            assertSame(output, view.snappableY.first())
            assertEquals(view.location, view.getUnconnectedPortConnectionPoint(view.model.output))
        }
    }

    @Test
    fun shouldSpaceInputsSymmetricallyAroundOutput() {
        for ((width, spacing) in listOf(PortCount.TWO to 4, PortCount.THREE to 2, PortCount.ONE to 4)) {
            view.selectorBitsCount = width
            assertEquals(-view.bounds.minY, view.bounds.maxY)
            val inputs = view.model.dataInputPorts
            val step = spacing * Look.GRID
            val firstY = -(inputs.size - 1) * step / 2
            inputs.forEachIndexed { index, input ->
                val point = view.getPortView(input)!!.unconnectedConnectionPoint
                assertEquals((firstY + index * step).toDouble(), point.y)
            }
        }
    }

    @Test
    fun shouldKeepControlPortsOnLowerSlopeWhenResizing() {
        for (width in listOf(PortCount.TWO, PortCount.ONE, PortCount.THREE)) {
            view.selectorBitsCount = width
            val selector = view.getPortView(view.model.selector)!!.location
            val enable = view.getPortView(view.model.enable)!!.location
            assertEquals(view.bounds.minX + 3 * Look.GRID, selector.x)
            assertEquals(view.bounds.maxY - Look.GRID, selector.y)
            assertEquals(view.bounds.maxX - 3 * Look.GRID, enable.x)
            assertEquals(view.bounds.maxY - 2 * Look.GRID, enable.y)
        }
    }

    @Test
    fun shouldKeepAllPortsOnGridWhenResizing() {
        for (width in listOf(PortCount.TWO, PortCount.ONE, PortCount.THREE, PortCount.SIX)) {
            view.selectorBitsCount = width
            assertEquals(3 + (1 shl width.count), view.getPortViews().size)
            for (port in view.getPortViews()) {
                val point = port.unconnectedConnectionPoint
                assertEquals(0, point.xInt % Look.GRID)
                assertEquals(0, point.yInt % Look.GRID)
            }
        }
    }
}
