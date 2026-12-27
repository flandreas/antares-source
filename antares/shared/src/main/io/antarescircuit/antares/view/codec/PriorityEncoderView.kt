package io.antarescircuit.antares.view.codec

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.codec.PriorityEncoder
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

class PriorityEncoderView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: PriorityEncoder = PriorityEncoder(),
) : OrientableRectangularVerticeView<PriorityEncoder>(styleProvider, model) {

    private val label = Label(
        font = styleProvider.getStyle(StyleType.TEXT).font,
        text = "PRI",
        rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
        horizontalAlignment = HorizontalAlignment.CENTER,
        verticalAlignment = VerticalAlignment.TOP,
    )

    var inputBitsCount: PortCount
        get() = model.inputBitsCount
        set(value) {
            if (value != inputBitsCount) {
                invalidate()
                model.inputBitsCount = value
                updateGeometry()
            }
        }

    var combineInputBits: Boolean
        get() = model.combineInputBits
        set(value) {
            if (value != combineInputBits) {
                invalidate()
                model.combineInputBits = value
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

    // Store the direction before mirroring, but show the actual side in the property editor.
    private var baseEnableDirection = SOUTH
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

    private fun localDirection(direction: Direction) =
        if (isVerticallyMirrored) direction.mirrorVertically() else direction

    var enableDirection: Direction
        get() = localDirection(baseEnableDirection)
        set(value) {
            baseEnableDirection = localDirection(value)
        }

    var enableLogic: Logic
        get() = model.enableLogic
        set(value) {
            model.enableLogic = value
            update()
        }

    init {
        modelExchanged(null)
    }

    override fun modelExchanged(oldModel: PriorityEncoder?) {
        super.modelExchanged(oldModel)
        updateGeometry()
    }

    override val canMirror: Boolean get() = true

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        label.mirrorHorizontally(x - location.x)
    }

    override fun mirrorVertically(y: Double) {
        super.mirrorVertically(y)
        label.mirrorVertically(y - location.y)
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("enableDirection")?.let { baseEnableDirection = Direction.withName(it) }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (baseEnableDirection != SOUTH) {
            writer.writeString("enableDirection", baseEnableDirection.customName)
        }
    }

    private fun updateGeometry() {
        clearPortViews()
        val spacing = if (model.inputPorts.size <= 4) 4 else 2
        val center = 2
        val halfSpan = model.inputPorts.lastIndex * spacing / 2
        val halfHeight = maxOf(2, halfSpan) + 2
        val east = -LENGTH
        setBounds(east - w(10), h(center - halfHeight), w(10), h(2 * halfHeight))

        // O is the snapping origin, with V four grid units below it.
        addPortView(DigitalPortView(styleProvider, model.output, east, 0, EAST, INTERNAL))
        addPortView(DigitalPortView(styleProvider, model.valid, east, hInt(4), EAST, INTERNAL))
        model.inputPorts.forEachIndexed { index, port ->
            val y = center - halfSpan + index * spacing
            addPortView(DigitalPortView(styleProvider, port, east - widthInt, hInt(y), WEST, INTERNAL))
        }
        addPortView(DigitalPortView(styleProvider, model.enable, 0, 0, baseEnableDirection, INTERNAL))
        if (isHorizontallyMirrored) super.mirrorHorizontally(location.x)
        if (isVerticallyMirrored) super.mirrorVertically(location.y)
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
        // Leave room for EN when it shares the label's edge on compact symbols.
        val compact = model.inputPorts.size <= 2 && !(baseEnableDirection == NORTH && useEnablePort)
        val inset = h(if (compact) 0.5 else 3.0)
        label.verticalAlignment = if (isVerticallyMirrored) VerticalAlignment.BOTTOM else VerticalAlignment.TOP
        label.location = Point2D(middleX, if (isVerticallyMirrored) bounds.maxY - inset else bounds.minY + inset)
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
