package io.antarescircuit.antares.view.arithmetic

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.arithmetic.Counter
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotation
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotationEvent
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.model.signal.DigitalSignalRepresenter
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.event.EventHandler
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.RotationDisplayStrategy
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.jabbah.graph.model.IgnoredSimulationEvents
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class CounterView(
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	model: Counter = Counter()
) : OrientableRectangularVerticeView<Counter>(styleProvider, model), DigitalSignalRepresenter {

	companion object {
		private const val WIDTH = 18
		private const val CONTROL_BLOCK_HEIGHT = 24
		private const val DATA_ELEMENT_HEIGHT = 4
		private const val LABEL_INSET_Y = Look.SCALE
		private const val LABEL_INSET_X = Look.SCALE
		private const val VALUE_PADDING_X = 3.0
		private const val VALUE_PADDING_Y = 2.0
		private const val VALUE_BLOCK_INSET = 2.0

        private val CONTROL_BLOCK_SHAPE = System.createPath()
			.moveTo(LENGTH + w(2), h(-2))
			.lineTo(LENGTH + w(2), h(-4))
			.lineTo(LENGTH.toDouble(), h(-4))
			.lineTo(LENGTH.toDouble(), -h(2) -h((CONTROL_BLOCK_HEIGHT)))
			.lineTo(LENGTH + w(WIDTH), -h(2) -h(CONTROL_BLOCK_HEIGHT))
			.lineTo(LENGTH + w(WIDTH), h(-4))
			.lineTo(LENGTH + w(WIDTH) - w(2), h(-4))
			.lineTo(LENGTH + w(WIDTH) - w(2), h(-2))
			.close()
	}

    private val controlBlockShape = CONTROL_BLOCK_SHAPE.clone()

    internal val label = Label(
		font = styleProvider.getStyle(StyleType.TEXT).font,
		text = "CTR",
		rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
		horizontalAlignment = HorizontalAlignment.CENTER,
		verticalAlignment = VerticalAlignment.TOP
	)

	private val valueLabel = Label(
		font = font,
		text = "",
		rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
		horizontalAlignment = HorizontalAlignment.CENTER,
		verticalAlignment = VerticalAlignment.BOTTOM
	)

	private val dataValueLabel = Label(
		font = font,
		text = "",
		rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
		horizontalAlignment = HorizontalAlignment.CENTER,
		verticalAlignment = VerticalAlignment.CENTER,
	)

	private val notationChangedHandler: EventHandler<CurrentDigitalSignalNotationEvent> = {
		invalidate()
		updateLabels()
		validate()
	}

	/** ---- UI bean properties */

	var bitWidth: BitWidth
		get() = model.bitWidth
		set(value) {
			if (value != bitWidth) {
				invalidate()
				model.bitWidth = value
				updateDataPortViews()
				invalidate()
				updateGeometry()
			}
		}

	var branchCount: BranchCount
		get() = model.branchCount
		set(value) {
			if (value != branchCount) {
				invalidate()
				model.branchCount = value
				updateDataPortViews()
				invalidate()
				updateGeometry()
			}
		}

	override var signalRepresentation: DigitalSignalRepresentation = DigitalSignalRepresentation.getSystemDefault()
		set(value) {
			if (field != value) {
				invalidate()
				field = value
				updateLabels()
				validate()
			}
		}

	var enableInputLogic: Logic
		get() = model.enableInputLogic
		set(value) {
			model.enableInputLogic = value
		}

	var enableOutputLogic: Logic
		get() = model.enableOutputLogic
		set(value) {
			model.enableOutputLogic = value
		}

	/** Text keeps the full unsigned 64-bit range accessible to the Swing property editor. */
	var maximumValue: String
		get() = model.maximumValue.toString()
		set(value) {
			model.maximumValue = value.toULong()
		}

	var masterSlave: Boolean
		get() = model.masterSlave
		set(value) {
			model.masterSlave = value
		}

	var clockLogic: Logic
		get() = model.clockLogic
		set(value) {
			model.clockLogic = value
		}

	var loadCountLogic: Logic
		get() = model.loadCountLogic
		set(value) {
			model.loadCountLogic = value
		}

	var upDownLogic: Logic
		get() = model.upDownLogic
		set(value) {
			model.upDownLogic = value
		}

	/** ---- Life cycle */

	init {
		modelExchanged(null)
		updateGeometry()
		BaseModule.eventBus.register(CurrentDigitalSignalNotationEvent::class, notationChangedHandler)
	}

	override fun dispose() {
		BaseModule.eventBus.unregister(notationChangedHandler)
		super.dispose()
	}

	override fun modelExchanged(oldModel: Counter?) {
		super.modelExchanged(oldModel)
        addControlPortViews()
        mirrorNewPortViews()
		addDataPortViews()
		updateLabels()
	}

	private fun addControlPortViews() {
		// Clock
		addPortView(DigitalPortView(
			styleProvider,
			model.clockInput,
			LENGTH,
			-hInt(7),
			Direction.WEST,
			PortLabelPosition.INTERNAL))

		// Input enable
		addPortView(DigitalPortView(
			styleProvider,
			model.enableInput,
			LENGTH,
			-hInt(10),
			Direction.WEST,
			PortLabelPosition.INTERNAL))

		// Output enable
		addPortView(DigitalPortView(
			styleProvider,
			model.enableOutput,
			LENGTH,
			-hInt(13),
			Direction.WEST,
			PortLabelPosition.INTERNAL))

		// Up/Down
		addPortView(DigitalPortView(
			styleProvider,
			model.upDownInput,
			LENGTH,
			-hInt(16),
			Direction.WEST,
			PortLabelPosition.INTERNAL))

		// Load/Count
		addPortView(DigitalPortView(
			styleProvider,
			model.loadCountInput,
			LENGTH,
			-hInt(19),
			Direction.WEST,
			PortLabelPosition.INTERNAL))

		// Reset
		addPortView(DigitalPortView(
			styleProvider,
			model.resetInput,
			LENGTH,
			-hInt(22),
			Direction.WEST,
			PortLabelPosition.INTERNAL))

		// Carry out
		addPortView(DigitalPortView(
			styleProvider,
			model.carryOutOutput,
			LENGTH + wInt(WIDTH),
			-hInt(7),
			Direction.EAST,
			PortLabelPosition.INTERNAL))
	}

    private fun addDataPortViews() {
        val firstIndex = getPortViews().size
		for (i in 0 until model.branchCount.count) {
			// Input
			addPortView(DigitalPortView(
				styleProvider,
				model.getDataInput(i),
				LENGTH,
				(i * h(DATA_ELEMENT_HEIGHT)).toInt(),
				Direction.WEST,
				PortLabelPosition.INTERNAL))
			// Output
			addPortView(DigitalPortView(
				styleProvider,
				model.getDataOutput(i),
				LENGTH + w(WIDTH).toInt(),
				(i * h(DATA_ELEMENT_HEIGHT)).toInt(),
				Direction.EAST,
				PortLabelPosition.HIDE))
        }
        mirrorNewPortViews(firstIndex)
    }

	private fun updateDataPortViews() {
		getPortViews().filter { it.port.portId >= Counter.DATA_START_PORT_ID }.forEach {
			removePortView(it)
			it.dispose()
		}
		addDataPortViews()
		updateLabels()
	}

	/** ---- [Component] */

	override fun rotationChanged(newRotation: Rotation) {
		super.rotationChanged(newRotation)
		label.ownerRotation = rotation
		valueLabel.ownerRotation = rotation
		dataValueLabel.ownerRotation = rotation
	}

	/** ---- [AbstractGraphElementView] */

	/** Shows internal state only, which is hidden at speeds that hide the state of nets. */
	override val showsStateAtAnySpeed: Boolean get() = false

	/** Updates its contents upon simulation events at any speed, see [handleStateChanged]. */
	override val ignoredSimulationEvents: Int get() = IgnoredSimulationEvents.NONE

	override fun handleStateChanged(event: GraphElementEvent) {
		super.handleStateChanged(event)
		if (event.reason == Counter.STATE_CHANGED_VALUE) {
			invalidate()
			valueLabel.text = CurrentDigitalSignalNotation.notation.notate(model.value, signalRepresentation)
			validate()
		} else if (event.reason == null && event.signalHandler == null) {
			invalidate()
			updateLabels()
			validate()
		}
	}

	/** ---- [Storable] */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writeString("representation", signalRepresentation.customName)
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		signalRepresentation = DigitalSignalRepresentation.withName(reader.readString("representation"))
	}

	override fun allResolutionDone() {
		updateGeometry()
	}

	/** ---- [CounterView] */

	private fun updateLabels() {
		val notation = CurrentDigitalSignalNotation.notation
		// Show the cycle length. The full 64-bit cycle has 2^64 states, which exceeds ULong.
		label.text = if (model.maximumValue == ULong.MAX_VALUE) {
			"CTR"
		} else {
			"CTR ${notation.notate(model.maximumValue + 1UL, signalRepresentation)}"
		}
		if (label.bounds.width > w(WIDTH) - 2 * LABEL_INSET_X) {
			label.text = "CTR"
		}
		valueLabel.text = notation.notate(model.value, signalRepresentation)
	}

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        controlBlockShape.mirrorHorizontally(x - location.x)
        positionLabels()
    }

    override fun mirrorVertically(y: Double) {
        super.mirrorVertically(y)
        controlBlockShape.mirrorVertically(y - location.y)
        positionLabels()
    }

    private fun updateGeometry() {
        val top = -h(DATA_ELEMENT_HEIGHT) / 2 - h(CONTROL_BLOCK_HEIGHT)
        val height = h(CONTROL_BLOCK_HEIGHT) + model.branchCount.count * h(DATA_ELEMENT_HEIGHT)
        setBounds(
            if (isHorizontallyMirrored) -LENGTH - w(WIDTH) else LENGTH.toDouble(),
            if (isVerticallyMirrored) -top - height else top,
            w(WIDTH),
            height,
        )
        positionLabels()
        update()
    }

    private fun positionLabels() {
        val inset = h(DATA_ELEMENT_HEIGHT) / 2 + LABEL_INSET_Y
        label.verticalAlignment = if (isVerticallyMirrored) VerticalAlignment.BOTTOM else VerticalAlignment.TOP
        valueLabel.verticalAlignment = if (isVerticallyMirrored) VerticalAlignment.TOP else VerticalAlignment.BOTTOM
        label.location = Point2D(bounds.centerX, if (isVerticallyMirrored) bounds.maxY - LABEL_INSET_Y else bounds.minY + LABEL_INSET_Y)
        valueLabel.location = Point2D(bounds.centerX, if (isVerticallyMirrored) inset else -inset)
    }

    private fun dataBlockY(index: Int): Int {
        val offset = index * hInt(DATA_ELEMENT_HEIGHT)
        return (if (isVerticallyMirrored) -offset else offset) - hInt(DATA_ELEMENT_HEIGHT) / 2
    }

	override fun drawImpl(context: DrawContext) {
		if (shadow) {
		    drawShadow(context)
		}

		drawImplBeforeBorder(context)
		drawShape(context, getApplicableForegroundColor(context), getApplicableBackgroundColor(context))
		drawImplAfterBorder(context)
	}

	private fun drawShadow(context: DrawContext) {
		DropShadow.draw(context, transparency) {
			context.g.fill(controlBlockShape)

			repeat(model.branchCount.count) { index ->
                context.g.fillRect(xInt, dataBlockY(index), wInt(WIDTH), hInt(DATA_ELEMENT_HEIGHT))
			}
		}
	}

	private fun drawShape(context: DrawContext, foregroundColor: Color, backgroundColor: Color) {
		drawControlBlock(context, foregroundColor, backgroundColor)
		drawDataBlocks(context, foregroundColor, backgroundColor)
	}

	private fun drawControlBlock(context: DrawContext, foregroundColor: Color, backgroundColor: Color) {
		context.g.color = backgroundColor
		context.g.fill(controlBlockShape)
		context.g.stroke = stroke
		context.g.color = foregroundColor
		context.g.draw(controlBlockShape)

		label.draw(context)
		if (context.castedAppContext<GraphApplicationContext>()!!.showNetState) {
			drawSignalValue(context, valueLabel, DigitalSignalFactory.of(model.bitWidth, model.value), w(WIDTH) - w(4))
		}
	}

	private fun drawDataBlocks(context: DrawContext, foregroundColor: Color, backgroundColor: Color) {
		context.g.stroke = stroke
		val showValues = context.castedAppContext<GraphApplicationContext>()!!.showNetState
        val dataRepresentation = if (model.dataElementBitWidth.width == 1) {
            DigitalSignalRepresentation.BINARY
        } else {
            signalRepresentation
        }
        repeat(model.branchCount.count) { index ->
            val y = dataBlockY(index)
            context.g.color = backgroundColor
            context.g.fillRect(xInt, y, wInt(WIDTH), hInt(DATA_ELEMENT_HEIGHT))
			context.g.color = foregroundColor
            context.g.drawRect(xInt, y, wInt(WIDTH), hInt(DATA_ELEMENT_HEIGHT))
			if (showValues) {
                dataValueLabel.location = Point2D(bounds.centerX, y + h(DATA_ELEMENT_HEIGHT) / 2)
                val signal = model.getDataOutput(index).getOutgoingSignal()!!
                drawSignalValue(context, dataValueLabel, signal, w(WIDTH) - w(6), dataRepresentation)
			}
		}
	}

    private fun drawSignalValue(
        context: DrawContext,
        label: Label,
        signal: DigitalSignal,
        maxWidth: Double,
        representation: DigitalSignalRepresentation = signalRepresentation,
    ) {
        label.text = CurrentDigitalSignalNotation.notation.notate(signal, representation)
		label.font = font
		val maxHeight = h(DATA_ELEMENT_HEIGHT) - 2 * VALUE_BLOCK_INSET
		while (label.font.size > 1 &&
			(label.bounds.width + 2 * VALUE_PADDING_X > maxWidth || label.bounds.height + 2 * VALUE_PADDING_Y > maxHeight)) {
			label.font = font.deriveFont(label.font.size - 1)
		}

		val oldColor = context.g.color
		val signalColor = signal.color
		context.g.color = transparent.applyTo(signalColor.foregroundColor)
		context.g.fillRect(
			label.bounds.x - VALUE_PADDING_X,
			label.bounds.y - VALUE_PADDING_Y,
			label.bounds.width + 2 * VALUE_PADDING_X,
			label.bounds.height + 2 * VALUE_PADDING_Y,
		)
		label.color = transparent.applyTo(signalColor.textColor)
		label.draw(context)
		context.g.color = oldColor
	}
}
