package io.antarescircuit.jabbah.graph.view.net.edge

import dev.mokkery.verify
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import io.antarescircuit.jabbah.graphics.Graphics2DMockBuilder
import kotlin.test.Test

class EdgeViewBlockStylingTest {

    init {
        GraphViewTestRule.configure()
    }

    @Test
    fun shouldDrawBothSegmentsWhenOpenEndpointIsRepeated() {
        assertDrawsBend(
            Point2D(84, -672),
            Point2D(84, -609),
            Point2D(154, -609),
            Point2D(154, -609),
        )
    }

    @Test
    fun shouldPreserveTurnWhenOriginAndCornerAreRepeated() {
        assertDrawsBend(
            Point2D(84, -672),
            Point2D(84, -672),
            Point2D(84, -609),
            Point2D(84, -609),
            Point2D(154, -609),
        )
    }

    private fun assertDrawsBend(vararg points: Point2D) {
        val edge = EdgeViewImpl<Boolean>()
        points.forEach { edge.addSegmentPoint(it) }
        val graphics = Graphics2DMockBuilder().build()
        val context = DrawContext(graphics).apply { color = edge.color }

        EdgeViewBlockStyling(edge).draw(context)

        verify {
            graphics.fillRect(74, -672, 20, 73)
            graphics.fillRect(74, -619, 80, 20)
        }
    }
}
