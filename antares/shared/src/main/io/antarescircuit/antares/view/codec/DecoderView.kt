package io.antarescircuit.antares.view.codec

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.codec.Decoder
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Direction.*
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.RotationDisplayStrategy
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class DecoderView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Decoder = Decoder(),
) : OrientableRectangularVerticeView<Decoder>(styleProvider, model) {

    private val label = Label(
        font = styleProvider.getStyle(StyleType.TEXT).font,
        text = "DEC",
        rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
        horizontalAlignment = HorizontalAlignment.CENTER,
        verticalAlignment = VerticalAlignment.TOP,
    )

    var selectorBitsCount: PortCount
        get() = model.selectorBitsCount
        set(value) {
            if (value != selectorBitsCount) {
                invalidate()
                model.selectorBitsCount = value
                updateGeometry()
            }
        }

    var combineSelectBits: Boolean
        get() = model.combineSelectBits
        set(value) {
            if (value != combineSelectBits) {
                invalidate()
                model.combineSelectBits = value
                updateGeometry()
            }
        }

    var useEnablePort: Boolean
        get() = model.useEnablePort
        set(value) {
            invalidate()
            model.useEnablePort = value
            updateEnableLayout()
            invalidate()
            validate()
            update()
        }

    var enableDirection: Direction = SOUTH
        set(value) {
            require(value.isVertical())
            if (field != value) {
                invalidate()
                field = value
                updateEnableLayout()
                invalidate()
                update()
            }
        }

    var enableLogic: Logic
        get() = model.enableLogic
        set(value) {
            model.enableLogic = value
            update()
        }

    var triStateOutputs: Boolean
        get() = model.triStateOutputs
        set(value) {
            model.triStateOutputs = value
        }

    init {
        modelExchanged(null)
    }

    override fun modelExchanged(oldModel: Decoder?) {
        super.modelExchanged(oldModel)
        updateGeometry()
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("enableDirection")?.let { enableDirection = Direction.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (enableDirection != SOUTH) {
            writer.writeString("enableDirection", enableDirection.customName)
        }
    }

    private fun updateGeometry() {
        clearPortViews()
        val spacing = if (selectorBitsCount.count <= 2) 4 else 2
        val center = (model.selectPorts.size - 1) * 2
        val halfSpan = model.outputPorts.lastIndex * spacing / 2
        val top = center - halfSpan - 2
        val bottom = center + halfSpan + 2
        setBounds(LENGTH.toDouble(), h(top), w(10), h(bottom - top))

        // The first select pin is also the grid snapping origin.
        model.selectPorts.forEachIndexed { index, port ->
            addPortView(DigitalPortView(styleProvider, port, LENGTH, hInt(index * 4), WEST, INTERNAL))
        }
        model.outputPorts.forEachIndexed { index, port ->
            val y = center - halfSpan + index * spacing
            addPortView(DigitalPortView(styleProvider, port, LENGTH + widthInt, hInt(y), EAST, INTERNAL))
        }
        addPortView(DigitalPortView(styleProvider, model.enable, 0, 0, enableDirection, INTERNAL))
        updateEnableLayout()
        invalidate()
    }

    private fun updateEnableLayout() {
        val middleX = bounds.minX + width / 2
        val north = enableDirection == NORTH
        with(getPortView(model.enable)!!) {
            direction = enableDirection
            location = Point2D(middleX, if (north) bounds.minY else bounds.maxY)
            visible = useEnablePort
        }
        // Leave room for EN above DEC even on the compact one-bit symbol.
        val compact = selectorBitsCount.count == 1 && !(north && useEnablePort)
        label.location = Point2D(middleX, bounds.minY + h(if (compact) 0.5 else 3.0))
    }

    override fun rotationChanged(newRotation: Rotation) {
        super.rotationChanged(newRotation)
        label.ownerRotation = rotation
    }

    override fun drawImpl(context: DrawContext) {
        if (shadow) {
            DropShadow.draw(context, transparency) { context.g.fill(bounds) }
        }
        drawImplBeforeBorder(context)
        context.g.color = getApplicableBackgroundColor(context)
        context.g.fill(bounds)
        context.g.stroke = stroke
        context.g.color = getApplicableForegroundColor(context)
        context.g.draw(bounds)
        label.draw(context)
        drawImplAfterBorder(context)
    }
}
