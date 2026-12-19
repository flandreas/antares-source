package io.antarescircuit.antares.view.output

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.Graphics2D
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJvm
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LEDViewRenderingTest {
    @Test
    fun shouldClipLongNamesInsideTheBorderAndRestoreTheClip() {
        AntaresTestRule.configure()
        val view = LEDView(ledShape = LEDShape.AnnunciatorLight)
        view.location = Point2D(60, 32)
        view.name = "MMMMMMMMMMMMMMMM"
        view.annunciatorWidth = 32
        val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
        fun render(hidden: Boolean): BufferedImage {
            view.secretUntilLit = hidden
            val image = BufferedImage(180, 64, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try {
                graphics.setClip(1, 1, 178, 62)
                val clip = graphics.clipBounds
                val app = GraphApplicationContext(speed, ApplicationMode.EXECUTE)
                view.draw(DrawContext(Graphics2DJvm(graphics), appContext = app))
                assertEquals(clip, graphics.clipBounds)
                return image
            } finally {
                graphics.dispose()
            }
        }

        try {
            val blank = render(true)
            val labeled = render(false)
            val left = (view.location.x + view.x).toInt()
            val changedColumns = (0 until blank.width).filter { x ->
                (0 until blank.height).any { y -> blank.getRGB(x, y) != labeled.getRGB(x, y) }
            }
            assertTrue(changedColumns.isNotEmpty())
            assertTrue(changedColumns.all { it in left + 3 until left + view.widthInt - 3 })
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldUseStyleTextInEditModeAndApplySecrecyOnlyDuringExecution() {
        AntaresTestRule.configure()
        val view = LEDView(ledShape = LEDShape.AnnunciatorLight)
        val graphics = BufferedImage(160, 64, BufferedImage.TYPE_INT_RGB).createGraphics()
        try {
            view.name = "ALARM"
            view.secretUntilLit = true
            val colors = mutableListOf<Color>()
            val recording = object : Graphics2D by Graphics2DJvm(graphics) {
                override fun drawString(s: String, x: Int, y: Int) {
                    if (s == view.name) colors.add(color)
                }
            }
            val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
            fun draw(mode: ApplicationMode) {
                colors.clear()
                view.draw(DrawContext(recording, appContext = GraphApplicationContext(speed, mode)))
            }

            draw(ApplicationMode.EDIT)
            assertEquals(listOf(view.textColor), colors)
            draw(ApplicationMode.EXECUTE)
            assertEquals(emptyList(), colors)
            view.secretUntilLit = false
            draw(ApplicationMode.EXECUTE)
            assertEquals(listOf(view.lightColor.offColor.between(view.lightColor.onColor, 0.20f)), colors)
        } finally {
            graphics.dispose()
            view.dispose()
        }
    }
}
