package io.antarescircuit.antares.view.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.arithmetic.Counter
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color as SignalColor
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJvm
import io.antarescircuit.jabbah.draw.graphics.Graphics2D
import io.antarescircuit.jabbah.draw.graphics.TextRenderInfoFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CounterViewRenderingTest {

    @Test
    fun shouldShowIndividualBitsAlongsideTheSignedCount() {
        SwingUtilities.invokeAndWait {
            AntaresTestRule.configure()
            val originalNotation = CurrentDigitalSignalNotation.notation
            val view = CounterView(model = Counter(BitWidth.BW_4, BranchCount.BC_4))
            try {
                CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
                view.signalRepresentation = DigitalSignalRepresentation.SIGNED
                loadValue(view, 0b1010UL)
                val rendered = renderDataValues(view, ApplicationMode.EXECUTE, expectedCount = "-6₁₀")
                assertEquals(listOf("0", "1", "0", "1"), rendered.second)
            } finally {
                view.dispose()
                CurrentDigitalSignalNotation.notation = originalNotation
            }
        }
    }

	@Test
	fun shouldRenderCurrentOutputOfEachDataBlockOnlyDuringSimulation() {
		SwingUtilities.invokeAndWait {
			AntaresTestRule.configure()
			val originalNotation = CurrentDigitalSignalNotation.notation
			val view = CounterView(model = Counter(BitWidth.BW_8, BranchCount.BC_2))
			val signalHandler: SignalHandler = mock(MockMode.autofill)
			fun setInput(port: DigitalPort, value: Boolean) {
				port.setIncomingSignal(DigitalSignalFactory.of(value), signalHandler)
				Counter.CALCULATOR.calculate(view.model, view.model.createActorData(port), signalHandler)
			}
			try {
				CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
				view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
				view.model.executionInitialize(signalHandler)
				view.model.getDataInput(0).setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_4, 11), signalHandler)
				view.model.getDataInput(1).setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_4, 10), signalHandler)
				setInput(view.model.loadCountInput, true)
				setInput(view.model.clockInput, true)

				val edit = renderDataValues(view, ApplicationMode.EDIT)
				assertEquals(emptyList(), edit.second)
				val running = renderDataValues(view, ApplicationMode.EXECUTE)
				assertEquals(listOf("11₁₀", "10₁₀"), running.second)
				view.signalRepresentation = DigitalSignalRepresentation.HEXADECIMAL
				assertEquals(listOf("B", "A"), renderDataValues(view, ApplicationMode.EXECUTE).second)
				setInput(view.model.loadCountInput, false)
				setInput(view.model.clockInput, false)
				setInput(view.model.clockInput, true)
				assertEquals(listOf("C", "A"), renderDataValues(view, ApplicationMode.EXECUTE).second)

				setInput(view.model.enableOutput, true)
				val disabled = renderDataValues(view, ApplicationMode.EXECUTE)
				assertEquals(listOf("Z", "Z"), disabled.second)
				val preview = BufferedImage(840, 480, BufferedImage.TYPE_INT_RGB)
				val graphics = preview.createGraphics()
				try {
					listOf(edit.first, running.first, disabled.first).forEachIndexed { index, image ->
						graphics.drawImage(image, index * 280, 0, null)
					}
				} finally {
					graphics.dispose()
				}
				val file = File("build/counter-data-values.png")
				file.parentFile.mkdirs()
				ImageIO.write(preview, "png", file)
				ImageIO.write(edit.first.getSubimage(15, 0, 255, 360), "png", File("build/counter-edit.png"))
				ImageIO.write(running.first.getSubimage(15, 0, 255, 360), "png", File("build/counter-sim.png"))
			} finally {
				view.dispose()
				CurrentDigitalSignalNotation.notation = originalNotation
			}
		}
	}

	@Test
	fun shouldRenderSingleFullWidthDataBlocks() {
		SwingUtilities.invokeAndWait {
			AntaresTestRule.configure()
			val originalNotation = CurrentDigitalSignalNotation.notation
			val views = listOf(BitWidth.BW_1, BitWidth.BW_8, BitWidth.of(64)).map {
				CounterView(model = Counter(it, BranchCount.BC_1))
			}
			val preview = BufferedImage(840, 480, BufferedImage.TYPE_INT_RGB)
			val graphics = preview.createGraphics()
			try {
				CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
				views.forEachIndexed { index, view ->
					view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
					loadValue(view, view.model.bitWidth.maxValue)
					assertEquals(emptyList(), renderDataValues(view, ApplicationMode.EDIT).second)
					val rendered = renderDataValues(view, ApplicationMode.EXECUTE)
					val expected = CurrentDigitalSignalNotation.notation.notate(view.model.bitWidth.maxValue, view.signalRepresentation)
					assertEquals(listOf(expected), rendered.second)
					graphics.drawImage(rendered.first, index * 280, 0, null)
				}
				val file = File("build/counter-single-branch.png")
				file.parentFile.mkdirs()
				ImageIO.write(preview, "png", file)
			} finally {
				graphics.dispose()
				views.forEach { it.dispose() }
				CurrentDigitalSignalNotation.notation = originalNotation
			}
		}
	}

	@Test
	fun shouldUseSignalColorsAndFitLargeValues() {
		SwingUtilities.invokeAndWait {
			AntaresTestRule.configure()
			val originalNotation = CurrentDigitalSignalNotation.notation
			val views = listOf(
				CounterView(),
				CounterView(model = Counter(BitWidth.BW_8, BranchCount.BC_2)),
				CounterView(model = Counter(BitWidth.of(64), BranchCount.BC_2)),
			)
			try {
				CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
				views.last().customFont = views.last().font.deriveFont(32)
				val values = listOf(5UL, 0xABUL, ULong.MAX_VALUE)
				val preview = BufferedImage(840, 480, BufferedImage.TYPE_INT_RGB)
				val graphics = preview.createGraphics()
				try {
					views.forEachIndexed { index, view ->
						view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
						loadValue(view, values[index])
						val rendered = renderDataValues(view, ApplicationMode.EXECUTE)
						graphics.drawImage(rendered.first, index * 280, 0, null)
					}
				} finally {
					graphics.dispose()
				}
				val file = File("build/counter-value-colors.png")
				file.parentFile.mkdirs()
				ImageIO.write(preview, "png", file)
			} finally {
				views.forEach { it.dispose() }
				CurrentDigitalSignalNotation.notation = originalNotation
			}
		}
	}

	private fun loadValue(view: CounterView, value: ULong) {
		val handler: SignalHandler = mock(MockMode.autofill)
		val counter = view.model
		counter.executionInitialize(handler)
		for (index in 0 until counter.branchCount.count) {
			val input = counter.getDataInput(index)
			input.setIncomingSignal(DigitalSignalFactory.of(input.bitWidth, value.shr(index * input.bitWidth.width).and(input.bitWidth.maxValue)), handler)
		}
		counter.loadCountInput.setIncomingSignal(DigitalSignalFactory.of(true), handler)
		counter.clockInput.setIncomingSignal(DigitalSignalFactory.of(true), handler)
		Counter.CALCULATOR.calculate(counter, counter.createActorData(counter.clockInput), handler)
	}

	private data class RenderedText(val text: String, val center: Point2D, val color: SignalColor)

    private fun renderDataValues(
        view: CounterView,
        mode: ApplicationMode,
        expectedCount: String? = null,
    ): Pair<BufferedImage, List<String>> {
		val image = BufferedImage(280, 480, BufferedImage.TYPE_INT_RGB)
		val graphics = image.createGraphics()
		val drawnText = mutableListOf<RenderedText>()
		val valueBoxes = mutableListOf<Pair<java.awt.geom.Rectangle2D, SignalColor>>()
		val delegate = Graphics2DJvm(graphics)
		val recording = object : Graphics2D by delegate {
			override fun drawString(s: String, x: Int, y: Int) {
				val bounds = TextRenderInfoFactory.measureSingleLineText(s, font).textBounds
				drawnText.add(RenderedText(s, transform.transform(Point2D(x + bounds.centerX, y + bounds.centerY)), color))
				delegate.drawString(s, x, y)
			}

			override fun fillRect(x: Double, y: Double, w: Double, h: Double) {
				val bounds = graphics.transform.createTransformedShape(java.awt.geom.Rectangle2D.Double(x, y, w, h)).bounds2D
				valueBoxes.add(bounds to color)
				delegate.fillRect(x, y, w, h)
			}
		}
		try {
			graphics.color = Color.WHITE
			graphics.fillRect(0, 0, image.width, image.height)
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
			graphics.scale(1.5, 1.5)
			view.location = Point2D(20.0, 190.0)
			val context = DrawContext(recording, appContext = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED)), mode))
			val transform = graphics.transform
			view.draw(context)
			assertEquals(transform, graphics.transform)
			val expectedX = (view.location.x + view.x + view.width / 2) * 1.5
			fun assertValueBox(text: RenderedText, signalColor: io.antarescircuit.jabbah.draw.graphics.CompositeColor, maxWidth: Double) {
				val (bounds, color) = valueBoxes.single { (bounds, _) -> bounds.contains(text.center.x, text.center.y) }
				assertEquals(signalColor.foregroundColor, color)
				assertEquals(signalColor.textColor, text.color)
				assertTrue(bounds.width <= maxWidth * 1.5)
				assertTrue(bounds.height <= 24 * 1.5)
			}
			val values = (0 until view.branchCount.count).flatMap { index ->
				val expectedY = (view.location.y + index * 28) * 1.5
				val texts = drawnText.filter { abs(it.center.x - expectedX) < 3 && abs(it.center.y - expectedY) < 3 }
				if (mode.isExecute()) {
					assertEquals(1, texts.size)
					assertValueBox(texts.single(), view.model.getDataOutput(index).getOutgoingSignal()!!.color, view.width - 42)
				}
				texts.map { it.text }
			}
			if (mode.isExecute()) {
				val controlText = drawnText.single {
					abs(it.center.x - expectedX) < 3 && it.center.y > (view.location.y - 42) * 1.5 && it.center.y < (view.location.y - 14) * 1.5
				}
                if (expectedCount != null) assertEquals(expectedCount, controlText.text)
				assertValueBox(controlText, DigitalSignalFactory.of(view.model.bitWidth, view.model.value).color, view.width - 28)
			}
			return image to values
		} finally {
			graphics.dispose()
		}
	}

	@Test
	fun shouldRenderCycleLengthTitlesInsideCounterSymbols() {
		SwingUtilities.invokeAndWait {
			AntaresTestRule.configure()
			val originalNotation = CurrentDigitalSignalNotation.notation
			val views = mutableListOf<CounterView>()
			val image = BufferedImage(840, 480, BufferedImage.TYPE_INT_RGB)
			val graphics = image.createGraphics()
			try {
				CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
				views.add(CounterView())
				views.add(CounterView(model = Counter(BitWidth.BW_8, BranchCount.BC_2)))
				views.add(CounterView(model = Counter(BitWidth.of(64), BranchCount.BC_2)))
				views[0].signalRepresentation = DigitalSignalRepresentation.DECIMAL
				views[1].signalRepresentation = DigitalSignalRepresentation.HEXADECIMAL
				views[2].signalRepresentation = DigitalSignalRepresentation.DECIMAL
				assertEquals(listOf("CTR 16₁₀", "CTR 100₁₆", "CTR"), views.map { it.label.text })

				graphics.color = Color.WHITE
				graphics.fillRect(0, 0, image.width, image.height)
				graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
				graphics.scale(1.5, 1.5)
				val context = DrawContext(Graphics2DJvm(graphics), appContext = GraphApplicationContext(CurrentSystemSpeedCategory(SystemSpeed(speed = SystemSpeed.DEFAULT_SPEED))))
				views.forEachIndexed { index, view ->
					assertTrue(view.label.bounds.minX >= view.x)
					assertTrue(view.label.bounds.maxX <= view.x + view.width)
					view.location = Point2D(30.0 + 175 * index, 190.0)
					val transform = graphics.transform
					view.draw(context)
					assertEquals(transform, graphics.transform)
				}
				val file = File("build/counter-titles.png")
				file.parentFile.mkdirs()
				ImageIO.write(image, "png", file)
			} finally {
				graphics.dispose()
				views.forEach { it.dispose() }
				CurrentDigitalSignalNotation.notation = originalNotation
			}
		}
	}
}
