package io.antarescircuit.jabbah.base.geom

import io.antarescircuit.jabbah.base.System
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PathTest {

    @Test
    fun shouldMirrorClosedPathAroundOffsetAxes() {
        val path = System.createPath().moveTo(0, 0).lineTo(4, 0).lineTo(4, 6).lineTo(0, 6).close()
        path.mirrorHorizontally(10.0)
        assertEquals(Rectangle2D(16, 0, 4, 6), path.boundingBox)
        assertFalse(path.contains(2.0, 3.0))
        assertTrue(path.contains(18.0, 3.0))

        path.mirrorVertically(-2.0)
        assertEquals(Rectangle2D(16, -10, 4, 6), path.boundingBox)
        assertTrue(path.intersects(17.0, -8.0, 1.0, 1.0))

        path.mirrorHorizontally(10.0)
        path.mirrorVertically(-2.0)
        assertEquals(Rectangle2D(0, 0, 4, 6), path.boundingBox)
    }

    @Test
    fun shouldReflectBoundsOfQuadraticAndCubicCurves() {
        val path = System.createPath()
            .moveTo(1, 2)
            .quadTo(-3, 8, 4, 5)
            .curveTo(9, 3, 5, -6, 6, 2)
        val original = Rectangle2D(path.boundingBox)
        path.mirrorHorizontally(2.0)
        path.mirrorVertically(1.0)
        with(path.boundingBox) {
            assertEquals(4.0 - original.maxX, minX, 1e-9)
            assertEquals(2.0 - original.maxY, minY, 1e-9)
            assertEquals(original.width, width, 1e-9)
            assertEquals(original.height, height, 1e-9)
        }
    }
}
