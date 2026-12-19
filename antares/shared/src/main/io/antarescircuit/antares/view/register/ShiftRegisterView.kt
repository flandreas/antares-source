package io.antarescircuit.antares.view.register

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.register.ShiftRegister
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.HEXADECIMAL
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Path
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.RotationDisplayStrategy
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.model.IgnoredSimulationEvents
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView

class ShiftRegisterView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: ShiftRegister = ShiftRegister(),
) : OrientableRectangularVerticeView<ShiftRegister>(styleProvider, model) {

    companion object {
        private const val WIDTH = 18
        private const val CONTROL_PIN_SPACING = 3
        private const val CLOCK_ROW = -6
        private const val DATA_ELEMENT_HEIGHT = 4
        private const val LABEL_INSET_Y = Look.SCALE

        private fun createControlBlock(top: Double) = System.createPath()
            .moveTo(LENGTH + w(2), h(-2))
            .lineTo(LENGTH + w(2), h(-4))
            .lineTo(LENGTH.toDouble(), h(-4))
            .lineTo(LENGTH.toDouble(), top)
            .lineTo(LENGTH + w(WIDTH), top)
            .lineTo(LENGTH + w(WIDTH), h(-4))
            .lineTo(LENGTH + w(WIDTH) - w(2), h(-4))
            .lineTo(LENGTH + w(WIDTH) - w(2), h(-2))
            .close()
    }

    private lateinit var controlBlockShape: Path

    internal val label = Label(
        font = styleProvider.getStyle(StyleType.TEXT).font,
        text = "SRG",
        rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
        horizontalAlignment = HorizontalAlignment.CENTER,
        verticalAlignment = VerticalAlignment.TOP,
    )

    private val valueLabel = Label(
        font = font,
        text = "",
        rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
        horizontalAlignment = HorizontalAlignment.CENTER,
        verticalAlignment = VerticalAlignment.CENTER,
    )

    var numberOfStages: Int
        get() = model.numberOfStages
        set(value) {
            if (value == numberOfStages) return
            invalidate()
            model.numberOfStages = value
            updateGeometry()
        }

    var shiftDirection: Boolean
        get() = model.shiftDirection
        set(value) {
            if (value == shiftDirection) return
            invalidate()
            model.shiftDirection = value
            updateGeometry()
        }

    var parallelLoad: Boolean
        get() = model.parallelLoad
        set(value) {
            if (value == parallelLoad) return
            invalidate()
            model.parallelLoad = value
            updateGeometry()
        }

    var parallelOutput: Boolean
        get() = model.parallelOutput
        set(value) {
            if (value == parallelOutput) return
            invalidate()
            model.parallelOutput = value
            updateGeometry()
        }

    var combineDataBits: Boolean
        get() = model.combineDataBits
        set(value) {
            if (value == combineDataBits) return
            invalidate()
            model.combineDataBits = value
            updateGeometry()
        }

    var enableLogic: Logic
        get() = model.enableLogic
        set(value) {
            model.enableLogic = value
        }

    var resetLogic: Logic
        get() = model.resetLogic
        set(value) {
            model.resetLogic = value
        }

    var shiftLoadLogic: Logic
        get() = model.shiftLoadLogic
        set(value) {
            model.shiftLoadLogic = value
        }

    var clockLogic: Logic
        get() = model.clockLogic
        set(value) {
            model.clockLogic = value
        }

    init {
        modelExchanged(null)
    }

    override val showsStateAtAnySpeed get() = false
    override val ignoredSimulationEvents get() = IgnoredSimulationEvents.NONE

    override fun modelExchanged(oldModel: ShiftRegister?) {
        super.modelExchanged(oldModel)
        updateGeometry()
    }

    override fun allResolutionDone() = updateGeometry()

    override fun rotationChanged(newRotation: Rotation) {
        super.rotationChanged(newRotation)
        label.ownerRotation = rotation
        valueLabel.ownerRotation = rotation
    }

    private val dataRows: Int get() = if (combineDataBits) 2 else numberOfStages + 2

    private fun updateGeometry() {
        getPortViews().filter { it.port.owner !== model }.forEach {
            removePortView(it)
            it.dispose()
        }
        fun pin(port: DigitalPort, row: Int, side: Direction = Direction.WEST) {
            val x = if (side == Direction.WEST) LENGTH else LENGTH + wInt(WIDTH)
            val y = hInt(row)
            val view = getPortView(port)
            if (view == null) {
                addPortView(DigitalPortView(styleProvider, port, x, y, side))
            } else {
                view.location = Point2D(x.toDouble(), y.toDouble())
            }
        }
        // Stack the controls upwards so that the clock and data pins stay in place.
        var controlRow = CLOCK_ROW
        fun control(port: DigitalPort) {
            pin(port, controlRow)
            controlRow -= CONTROL_PIN_SPACING
        }
        control(model.clockInput)
        control(model.enableInput)
        if (shiftDirection) control(model.directionInput)
        if (parallelLoad) control(model.shiftLoadInput)
        control(model.resetInput)

        val top = h(controlRow - DATA_ELEMENT_HEIGHT / 2)
        controlBlockShape = createControlBlock(top)
        pin(model.serialLeft, 0)
        repeat(model.dataPortCount) { index ->
            val row = (index + 1) * DATA_ELEMENT_HEIGHT
            if (parallelLoad) pin(model.getDataInput(index), row)
            if (parallelOutput) pin(model.getDataOutput(index), row, Direction.EAST)
        }
        val serialRightRow = if (combineDataBits) 0 else (dataRows - 1) * DATA_ELEMENT_HEIGHT
        pin(model.serialRight, serialRightRow, Direction.EAST)
        setBounds(
            LENGTH.toDouble(),
            top,
            w(WIDTH),
            h(dataRows * DATA_ELEMENT_HEIGHT - DATA_ELEMENT_HEIGHT / 2) - top,
        )
        label.text = "SRG $numberOfStages"
        label.location = Point2D(x + width / 2.0, bounds.minY + LABEL_INSET_Y)
        update()
    }

    override fun drawImpl(context: DrawContext) {
        if (shadow) {
            drawShadow(context)
        }

        drawImplBeforeBorder(context)
        val foreground = getApplicableForegroundColor(context)
        val background = getApplicableBackgroundColor(context)
        val g = context.g
        g.color = background
        g.fill(controlBlockShape)
        g.stroke = stroke
        g.color = foreground
        g.draw(controlBlockShape)
        label.draw(context)

        val word = if (context.castedAppContext<GraphApplicationContext>()!!.showNetState) model.combinedValue() else null
        if (word != null) {
            // Leave room for the clock label and the inset at the bottom of the control block.
            drawValue(context, word, -h(4.5), w(7))
        }
        var top = -hInt(2)
        repeat(model.dataPortCount) { index ->
            val endStage = index == 0 || index == model.dataPortCount - 1
            val height = hInt(DATA_ELEMENT_HEIGHT) * if (endStage) 2 else 1
            g.color = background
            g.fillRect(LENGTH, top, wInt(WIDTH), height)
            g.color = foreground
            g.drawRect(LENGTH, top, wInt(WIDTH), height)
            if (word != null) {
                val signal = if (combineDataBits) word else DigitalSignalFactory.of(word.bitAt(index))
                drawValue(context, signal, top + height / 2.0, w(WIDTH - 6))
            }
            top += height
        }
        drawImplAfterBorder(context)
    }

    private fun drawShadow(context: DrawContext) {
        DropShadow.draw(context, transparency) {
            context.g.fill(controlBlockShape)
            var top = -hInt(2)
            repeat(model.dataPortCount) { index ->
                val endStage = index == 0 || index == model.dataPortCount - 1
                val height = hInt(DATA_ELEMENT_HEIGHT) * if (endStage) 2 else 1
                context.g.fillRect(LENGTH, top, wInt(WIDTH), height)
                top += height
            }
        }
    }

    private fun drawValue(context: DrawContext, signal: DigitalSignal, centerY: Double, maxWidth: Double) {
        valueLabel.text = CurrentDigitalSignalNotation.notation.notate(signal, HEXADECIMAL)
        valueLabel.font = font
        while (valueLabel.font.size > 1 && valueLabel.bounds.width + 6 > maxWidth) {
            valueLabel.font = valueLabel.font.deriveFont(valueLabel.font.size - 1)
        }
        valueLabel.location = Point2D(LENGTH + w(WIDTH) / 2, centerY)
        val box = valueLabel.bounds
        val color = signal.color
        val oldColor = context.g.color
        context.g.color = transparent.applyTo(color.foregroundColor)
        context.g.fillRect(box.x - 3, box.y - 2, box.width + 6, box.height + 4)
        valueLabel.color = transparent.applyTo(color.textColor)
        valueLabel.draw(context)
        context.g.color = oldColor
    }
}
