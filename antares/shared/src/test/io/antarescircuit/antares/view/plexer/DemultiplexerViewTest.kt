package io.antarescircuit.antares.view.plexer

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.Look
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class DemultiplexerViewTest {

    @Test
    fun shouldMirrorMultiplexerAboutTheInputAndKeepEveryPinOnGrid() {
        AntaresTestRule.configure()
        val mux = MultiplexerView()
        val demux = DemultiplexerView()
        try {
            val input = demux.getPortView(demux.model.input)!!
            for (width in listOf(PortCount.TWO, PortCount.SIX, PortCount.ONE)) {
                mux.selectorBitsCount = width
                demux.selectorBitsCount = width
                assertSame(input, demux.snappableX.first())
                assertSame(input, demux.snappableY.first())
                assertEquals(Point2D.ZERO, input.unconnectedConnectionPoint)
                assertEquals(3 + (1 shl width.count), demux.getPortViews().size)
                mux.getPortViews().zip(demux.getPortViews()).forEach { (left, right) ->
                    val point = right.unconnectedConnectionPoint
                    assertEquals(0, point.xInt % Look.GRID)
                    assertEquals(0, point.yInt % Look.GRID)
                    assertEquals(-left.unconnectedConnectionPoint.xInt, point.xInt)
                    assertEquals(left.unconnectedConnectionPoint.yInt, point.yInt)
                }
            }
        } finally {
            mux.dispose()
            demux.dispose()
        }
    }
}
