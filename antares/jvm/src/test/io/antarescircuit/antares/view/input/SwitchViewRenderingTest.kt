package io.antarescircuit.antares.view.input

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.view.output.LightColor
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJvm
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import io.antarescircuit.jabbah.graph.view.ControlViewSourceEvent
import io.antarescircuit.jabbah.graph.view.vertice.VerticeLabelPosition
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SwitchViewRenderingTest {
    @Test
    fun shouldUpdateIlluminationOnAnExistingControlView() {
        AntaresTestRule.configure()
        val bus = EventBusImpl()
        val source = SwitchView(eventBus = bus)
        source.labelPosition = VerticeLabelPosition.INTERNAL
        source.model.closedOnStart = true
        source.model.executionInitialize(mock(MockMode.autofill))
        val control = source.createControlView() as SwitchView
        control.isActiveControlView = true
        control.location = Point2D(80, 32)
        bus.register(ControlViewSourceEvent::class) { event ->
            if (event.type == ControlViewSourceEvent.Type.CHANGE && event.source === source) {
                control.sourcePropertiesChanged(source)
            }
        }

        val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
        val app = GraphApplicationContext(speed, ApplicationMode.EXECUTE)
        fun background(): Int {
            val image = BufferedImage(100, 64, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try {
                control.draw(DrawContext(Graphics2DJvm(graphics), appContext = app))
                val center = control.bounds.center
                return image.getRGB((control.location.x + center.x).toInt(), (control.location.y + center.y).toInt())
            } finally {
                graphics.dispose()
            }
        }

        try {
            val normal = background()
            source.illuminationColor = LightColor.RED
            assertEquals(LightColor.RED, control.illuminationColor)
            assertEquals(normal, background())
            source.illuminated = true
            val red = background()
            assertNotEquals(normal, red)
            source.illuminationColor = LightColor.GREEN
            assertNotEquals(red, background())
            source.illuminated = false
            assertEquals(normal, background())
            assertEquals(LightColor.GREEN, control.illuminationColor)
        } finally {
            control.dispose()
            source.dispose()
        }
    }

    @Test
    fun shouldClipLongNamesInsideTheBorderAndRestoreTheClip() {
        AntaresTestRule.configure()
        val view = SwitchView()
        view.location = Point2D(110, 32)
        view.labelPosition = VerticeLabelPosition.INTERNAL
        view.illuminated = true
        view.illuminationColor = LightColor.RED
        view.buttonWidth = 32
        val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
        fun render(name: String): BufferedImage {
            view.name = name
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
            val blank = render("")
            val labeled = render("MMMMMMMMMMMMMMMM")
            val left = (view.location.x + view.x).toInt()
            val changedColumns = (0 until blank.width).filter { x ->
                (0 until blank.height).any { y -> blank.getRGB(x, y) != labeled.getRGB(x, y) }
            }
            assertTrue(changedColumns.isNotEmpty())
            assertTrue(changedColumns.all { it in left + 4 until left + view.widthInt - 4 })
        } finally {
            view.dispose()
        }
    }
}
