package io.antarescircuit.antares.view.plexer

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJvm
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class DemultiplexerRenderingTest {
    @Test
    fun shouldDrawTheEnabledRouteOnlyDuringSimulation() {
        AntaresTestRule.configure()
        val view = DemultiplexerView()
        val speed = CurrentSystemSpeedCategory(SystemSpeed())
        val handler = ForwardSignalHandler(speed)
        val app = GraphApplicationContext(speed, ApplicationMode.EXECUTE, isPausing = true)

        fun render(context: GraphApplicationContext): BufferedImage {
            val image = BufferedImage(234, 328, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try {
                graphics.color = Color.WHITE
                graphics.fillRect(0, 0, image.width, image.height)
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                graphics.translate(26, 154)
                graphics.scale(2.0, 2.0)
                view.draw(DrawContext(Graphics2DJvm(graphics), appContext = context))
            } finally {
                graphics.dispose()
            }
            return image
        }

        try {
            val edit = render(app.copy(mode = ApplicationMode.EDIT))
            with(view.model) {
                executionInitialize(handler)
                enable.setIncomingSignal(DigitalSignalFactory.of(false), handler)
                selector.setIncomingSignal(DigitalSignalFactory.falseValue(selector.bitWidth), handler)
                input.setIncomingSignal(DigitalSignalFactory.of(true), handler)
                executionStart(handler)
                val simulation = render(app)
                enable.setIncomingSignal(DigitalSignalFactory.of(true), handler)
                val disabled = render(app)
                val start = view.getPortView(input)!!.location
                val end = view.getPortView(dataOutputPorts.first())!!.location
                val x = 26 + start.xInt + end.xInt
                val y = 154 + start.yInt + end.yInt
                assertNotEquals(edit.getRGB(x, y), simulation.getRGB(x, y))
                assertEquals(edit.getRGB(x, y), disabled.getRGB(x, y))
            }
        } finally {
            view.dispose()
        }
    }
}
