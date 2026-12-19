package io.antarescircuit.antares.view.output

import io.antarescircuit.antares.AntaresTestRule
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

class LEDViewRenderingTest {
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
