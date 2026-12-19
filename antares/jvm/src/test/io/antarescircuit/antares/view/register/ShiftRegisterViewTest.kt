package io.antarescircuit.antares.view.register

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.model.register.ShiftRegister
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.HEXADECIMAL
import io.antarescircuit.antares.view.DigitalGraphView
import io.antarescircuit.antares.view.net.DigitalEdgeView
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Graphics2D
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJvm
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import io.antarescircuit.jabbah.graph.view.Connection
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShiftRegisterViewTest {
    private fun shiftIn(model: ShiftRegister, value: Int) {
        val handler = mock<SignalHandler>(MockMode.autofill)
        model.executionInitialize(handler)
        model.resetInput.setIncomingSignal(DigitalSignalFactory.of(false), handler)
        model.enableInput.setIncomingSignal(DigitalSignalFactory.of(false), handler)
        if (model.parallelLoad) model.shiftLoadInput.setIncomingSignal(DigitalSignalFactory.of(false), handler)
        if (model.shiftDirection) model.directionInput.setIncomingSignal(DigitalSignalFactory.of(false), handler)
        val levels = listOf(model.clockLogic == Logic.NEGATIVE, model.clockLogic == Logic.POSITIVE)
        for (bit in model.numberOfStages - 1 downTo 0) {
            model.serialLeft.setIncomingSignal(DigitalSignalFactory.of(value and (1 shl bit) != 0), handler)
            for (level in levels) {
                model.clockInput.setIncomingSignal(DigitalSignalFactory.of(level), handler)
                model.act(handler, model.createActorData(model.clockInput))
            }
        }
    }

    @Test
    fun shouldShowWholeWordInControlBlockOnlyDuringSimulationWithoutParallelOutput() {
        SwingUtilities.invokeAndWait {
            AntaresTestRule.configure()
            val view = ShiftRegisterView()
            val image = BufferedImage(280, 950, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try {
                view.parallelOutput = false
                view.numberOfStages = 16
                view.clockLogic = Logic.NEGATIVE
                view.location = Point2D(20.0, 130.0)
                graphics.color = Color.WHITE
                graphics.fillRect(0, 0, image.width, image.height)
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                graphics.scale(1.5, 1.5)
                val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
                val delegate = Graphics2DJvm(graphics)
                val controls = mutableListOf<String>()
                val recording = object : Graphics2D by delegate {
                    override fun drawString(s: String, x: Int, y: Int) {
                        if (transform.transform(Point2D(x, y)).y < view.location.y * 1.5) controls.add(s)
                        delegate.drawString(s, x, y)
                    }
                }
                fun render(mode: ApplicationMode) {
                    controls.clear()
                    view.draw(DrawContext(recording, appContext = GraphApplicationContext(speed, mode)))
                }
                shiftIn(view.model, 0xABCD)
                val expected = CurrentDigitalSignalNotation.notation.notate(0xABCDUL, HEXADECIMAL)
                render(ApplicationMode.EDIT)
                assertTrue(expected !in controls)
                render(ApplicationMode.EXECUTE)
                assertTrue(expected in controls, controls.toString())
                ImageIO.write(image, "png", File("build/shift-register-word.png"))
            } finally {
                graphics.dispose()
                view.dispose()
            }
        }
    }

    @Test
    fun shouldFitControlBlockToVisiblePinsAndKeepResetConnected() {
        SwingUtilities.invokeAndWait {
            AntaresTestRule.configure()
            val view = ShiftRegisterView()
            val graph = DigitalGraphView()
            graph.add(view)
            val model = view.model
            val reset = model.resetInput
            val edge = DigitalEdgeView(net = DigitalNet().apply { connect(reset) })
            try {
                val point = view.getPortConnectionPoint(reset)
                edge.addSegmentPoint(point.add(Point2D(-100, 0)))
                edge.addSegmentPoint(point)
                graph.add(edge)
                edge.connectToDestination(Connection(view, reset))
                val clock = view.getPortView(model.clockInput)!!.locationY
                val spacing = clock - view.getPortView(model.enableInput)!!.locationY
                val height = view.height
                val labelY = view.label.location.y
                val data = view.getPortConnectionPoint(model.serialLeft)
                for ((direction, load) in listOf(true to false, true to true, false to true, false to false)) {
                    view.shiftDirection = direction
                    view.parallelLoad = load
                    val controls = listOfNotNull(
                        model.clockInput,
                        model.enableInput,
                        model.directionInput.takeIf { direction },
                        model.shiftLoadInput.takeIf { load },
                        reset,
                    )
                    controls.forEachIndexed { index, port ->
                        assertEquals(clock - spacing * index, view.getPortView(port)!!.locationY)
                    }
                    val extraHeight = (controls.size - 3) * spacing
                    assertEquals(height + extraHeight, view.height)
                    assertEquals(labelY - extraHeight, view.label.location.y)
                    assertEquals(data, view.getPortConnectionPoint(model.serialLeft))
                    assertEquals(view.getPortConnectionPoint(reset), edge.getSegmentPoint(edge.segmentPointCount - 1))
                }
            } finally {
                edge.unconnectFromDestination(lockEndpoint = true)
                edge.model.unconnect(reset)
                graph.dispose()
            }
        }
    }

    @Test
    fun shouldRenderAllControlLayoutsWithAlignedDataPins() {
        SwingUtilities.invokeAndWait {
            AntaresTestRule.configure()
            val view = ShiftRegisterView()
            val image = BufferedImage(1100, 340, BufferedImage.TYPE_INT_RGB)
            val graphics = image.createGraphics()
            try {
                graphics.color = Color.WHITE
                graphics.fillRect(0, 0, image.width, image.height)
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                graphics.scale(1.5, 1.5)
                val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
                val context = DrawContext(Graphics2DJvm(graphics), appContext = GraphApplicationContext(speed, ApplicationMode.EDIT))
                view.combineDataBits = true
                val options = listOf(false to false, true to false, false to true, true to true)
                options.forEachIndexed { index, (direction, load) ->
                    view.location = Point2D(20.0 + index * 182, 170.0)
                    view.shiftDirection = direction
                    view.parallelLoad = load
                    view.draw(context)
                    assertEquals(170.0, view.getPortConnectionPoint(view.model.serialLeft).y)
                }
                ImageIO.write(image, "png", File("build/shift-register-controls.png"))
            } finally {
                graphics.dispose()
                view.dispose()
            }
        }
    }

    @Test
    fun shouldLayOutEndStagesAndUpdateOptionalPins() {
        SwingUtilities.invokeAndWait {
            AntaresTestRule.configure()
            val view = ShiftRegisterView()
            try {
                assertEquals("SRG 4", view.label.text)
                val model = view.model
                val serial = view.getPortView(model.serialLeft)
                view.parallelLoad = true
                view.shiftDirection = true
                view.numberOfStages = 2
                assertEquals("SRG 2", view.label.text)
                assertEquals(11, view.getPortViews().size)
                assertEquals(serial, view.getPortView(model.serialLeft))
                val pitch = view.getPortView(model.getDataInput(0))!!.locationY
                assertTrue(pitch > 0)
                assertEquals(2 * pitch, view.getPortView(model.getDataOutput(1))!!.locationY)
                assertEquals(3 * pitch, view.getPortView(model.serialRight)!!.locationY)

                val splitHeight = view.height
                val image = BufferedImage(560, 420, BufferedImage.TYPE_INT_RGB)
                val graphics = image.createGraphics()
                try {
                    graphics.color = Color.WHITE
                    graphics.fillRect(0, 0, image.width, image.height)
                    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    graphics.scale(1.5, 1.5)
                    val speed = CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))
                    for (mode in listOf(ApplicationMode.EDIT, ApplicationMode.EXECUTE)) {
                        val edit = mode == ApplicationMode.EDIT
                        view.location = Point2D(if (edit) 20.0 else 205.0, 170.0)
                        view.numberOfStages = if (edit) 2 else 8
                        view.combineDataBits = !edit
                        if (!edit) {
                            assertEquals(9, view.getPortViews().size)
                            assertEquals(pitch, view.getPortView(model.getDataInput(0))!!.locationY)
                            assertEquals(pitch, view.getPortView(model.getDataOutput(0))!!.locationY)
                            assertEquals(0.0, view.getPortView(model.serialRight)!!.locationY)
                            assertEquals(splitHeight - 2 * pitch, view.height)
                        }
                        view.clockLogic = if (edit) Logic.NEGATIVE else Logic.POSITIVE
                        view.resetLogic = view.clockLogic
                        view.enableLogic = if (edit) Logic.POSITIVE else Logic.NEGATIVE
                        if (!edit) shiftIn(model, 0xA5)
                        view.draw(DrawContext(Graphics2DJvm(graphics), appContext = GraphApplicationContext(speed, mode)))
                    }
                    ImageIO.write(image, "png", File("build/shift-register.png"))
                } finally {
                    graphics.dispose()
                }
                val compactHeight = view.height
                view.numberOfStages = 16
                assertEquals(compactHeight, view.height)
                view.numberOfStages = 8
                view.combineDataBits = false
                assertEquals(compactHeight + 8 * pitch, view.height)
                assertEquals(9 * pitch, view.getPortView(model.serialRight)!!.locationY)
                assertEquals(23, view.getPortViews().size)
                view.parallelOutput = false
                view.parallelLoad = false
                view.shiftDirection = false
                assertEquals(5, view.getPortViews().size)
                assertEquals("SRG 8", view.label.text)
            } finally {
                view.dispose()
            }
        }
    }
}
