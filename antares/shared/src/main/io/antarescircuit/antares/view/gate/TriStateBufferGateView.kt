package io.antarescircuit.antares.view.gate

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.OutputAnnotation
import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.view.Handedness
import io.antarescircuit.antares.view.Handedness.LEFT
import io.antarescircuit.antares.view.Handedness.RIGHT
import io.antarescircuit.antares.view.module.AntaresViewModule
import io.antarescircuit.antares.view.port.AbstractAntaresPortView
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.antares.view.symbolstyle.SymbolStyle
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.Font
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.edit.Look.SCALE
import io.antarescircuit.jabbah.edit.model.Size
import io.antarescircuit.jabbah.edit.model.Size.LARGE
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.view.LabeledRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition
import io.antarescircuit.jabbah.graph.view.vertice.AbstractRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.vertice.AbstractVerticeView
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter
import kotlin.math.floor

class TriStateBufferGateView(
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	model: TriStateBufferGate = TriStateBufferGate()
) : LabeledRectangularVerticeView<TriStateBufferGate>(styleProvider, model, internalLabelText = "1") {

	/** Shows internal state only, which is hidden at speeds that hide the state of nets. */
	override val showsStateAtAnySpeed: Boolean get() = false

	companion object {
		private const val CONTROL_PORT_VIEW_OFFSET_Y = (AbstractAntaresPortView.LENGTH * 0.75).toInt()
	}

	var handedness: Handedness = RIGHT
		set(value) {
			if (field != value) {
				invalidate()
				field = value
				updateLayout()
				update()
			}
		}

	@Suppress("unused") // Reflection
	var inputPortName: String?
		get() = model.getPort<DigitalSignal>(1).name
		set(value) {
			if (model.getPort<DigitalSignal>(1).name != value) {
				model.getPort<DigitalSignal>(1).name = value
				update()
			}
		}

	@Suppress("unused") // Reflection
	var outputPortName: String?
		get() = model.getOutput<DigitalSignal>().name
		set(value) {
			invalidate()
			model.getOutput<DigitalSignal>().name = value
			invalidate()
		}

	@Suppress("unused") // Reflection
	var size: Size = LARGE
		set(value) {
			if (field != value) {
				invalidate()
				field = value
				updateLayout()
				validate()
			}
		}

	val isTriangleShape: Boolean get() =
		AntaresViewModule.currentSymbolStyle.symbolStyle == SymbolStyle.AMERICAN
		|| SymbolStyle.triStateAlwaysTriangle

	init {
		initExternalLabel(Direction.NORTH)
		modelExchanged(null)
	}

	/** ---- [AbstractVerticeView] */

	override fun modelExchanged(oldModel: TriStateBufferGate?) {
		super.modelExchanged(oldModel)

		val inputPortView = DigitalPortView(
			styleProvider = styleProvider,
			port = model.getInput(),
			direction = Direction.WEST,
			portLabelPosition = PortLabelPosition.EXTERNAL)
		addPortView(inputPortView)

		addPortView(DigitalPortView(
			styleProvider = styleProvider,
			port = model.getOutput(),
			direction = Direction.EAST,
			portLabelPosition = PortLabelPosition.EXTERNAL,
		))

		addPortView(DigitalPortView(
			styleProvider = styleProvider,
			port = model.getInput(2),
			direction = directionOfHandedness,
			portLabelPosition = PortLabelPosition.HIDE,
			length = AbstractAntaresPortView.LENGTH - (AbstractAntaresPortView.LENGTH * 0.25).toInt()))

		if (!isTriangleShape) {
			(model.getPort<DigitalSignal>(3) as DigitalPort).outputAnnotation = OutputAnnotation.TRI_STATE
		}

		updateLayout()
	}

	fun updateLayout() {
		invalidate()

		val inputPortView = getPortView(model.getInputPort())!!
		val outputPortView = getPortView(model.getOutputPort())!!
		val enablePortView = getPortView(model.getEnablePort())!!

		val f = size.factor.toDouble()
		val effWidth = w(6.0) * f

		inputPortView.setLocation(inputPortView.unconnectedLength.toDouble(), 0.0)
		outputPortView.setLocation(outputPortView.unconnectedLength + effWidth.toInt(), 0)
		enablePortView.setLocation(
			(enablePortView.unconnectedLength + effWidth / 2).toInt(),
			if (handedness == RIGHT) (CONTROL_PORT_VIEW_OFFSET_Y * f).toInt() else -(CONTROL_PORT_VIEW_OFFSET_Y * f).toInt(),
		)
		enablePortView.direction = directionOfHandedness

		// These bounds must fit both the American style (triangle) and the European style (rectangle)

		if (isTriangleShape) {
			// Layout for the standard triangle-shape
			val effHeight = 8.0 * f * SCALE
			setBounds(
				AbstractAntaresPortView.LENGTH.toDouble(),
				-h(4.0 * f),
				effWidth,
				effHeight
			)
		} else {
			// Layout for the european box-shape, but with reduced height due to the "enable" port.
			// The position and height of the box depend on the "handedness" property.
			val effHeight = floor((h(4) + CONTROL_PORT_VIEW_OFFSET_Y) * f)
			when (handedness) {
                RIGHT -> {
					setBounds(
						AbstractAntaresPortView.LENGTH.toDouble(),
						-h(4.0 * f),
						effWidth,
						effHeight
					)
				}
                LEFT -> {
					setBounds(
						AbstractAntaresPortView.LENGTH.toDouble(),
						-CONTROL_PORT_VIEW_OFFSET_Y * f,
						effWidth,
						effHeight
					)
				}
            }
		}

		updateGeometry()

		internalLabelStyle?.updateLabel(this)

		invalidate()
	}

	override val relativeExternalLabelLocation: Point2D get() =
		// For European symbol style (non-triangle), the origin is NOT vertically centered,
		// so use minY and maxY instead of height / 2
		if (handedness == RIGHT) {
			Point2D(bounds.centerX, bounds.minY - LABEL_DIST)
		} else {
			Point2D(bounds.centerX, bounds.maxY + LABEL_DIST)
		}

	override val internalLabelFont: Font get() = SymbolStyle.getSymbolFont(size, font)

	override fun updateGeometry() {
		super.updateGeometry()
		externalLabel.orientation = if (handedness == RIGHT) {
			Direction.NORTH
		} else {
			Direction.SOUTH
		}
	}

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writeString("controlOrientation", handedness.customName)
		if (size != LARGE) {
			writer.writeString("size", size.customName)
		}
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		if (reader.hasAttribute("controlOrientation")) {
			handedness = Handedness.withName(reader.readString("controlOrientation"))
		}
		if (reader.hasAttribute("size")) {
			size = Size.withName(reader.readString("size"))
		}
	}

	/** ---- [AbstractRectangularVerticeView] */

	override fun drawImpl(context: DrawContext) {
		val oldColor = context.g.color

		drawImplBeforeBorder(context)

		AntaresViewModule.currentSymbolStyle.symbolStyle.drawTriStateBufferGate(
			this, context, getApplicableForegroundColor(context), getApplicableBackgroundColor(context), stroke)

		if (size == LARGE) {
			GateMnemonic.drawTriStateBuffer(this, context, getApplicableForegroundColor(context))
		}

		drawImplAfterBorder(context)

		context.g.color = oldColor
	}

	override fun getApplicableBackgroundColor(context: DrawContext): Color {
		return if (isTriangleShape && context.castedAppContext<GraphApplicationContext>()!!.isExecute && GateMnemonic.require(this, context)) {
			// Don't draw the custom TriStateBufferGateView background; it could make the GateMnemonic unreadable
			if (context.useContextColors) {
				transparent.applyTo(context.color!!.backgroundColor)
			} else {
				transparent.applyTo(styleProvider.getStyle(StyleType.BACKGROUND).color.backgroundColor)
			}
			styleProvider.getStyle(StyleType.BACKGROUND).color.backgroundColor
		} else {
			super.getApplicableBackgroundColor(context)
		}
	}

	/** ---- [TriStateBufferGateView] */

	@Suppress("unused") // Reflection
	var enableLogic: Logic
		get() = model.enableLogic
		set(value) {
			model.enableLogic = value
			update()
		}

	var bitWidth: BitWidth
		get() = model.bitWidth
		set(value) {
			model.bitWidth = value
		}

	private val directionOfHandedness: Direction get() =
		when (handedness) {
			RIGHT -> Direction.SOUTH
			LEFT -> Direction.NORTH
		}
}