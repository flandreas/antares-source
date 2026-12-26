package io.antarescircuit.view.arithmetic

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.geom.Direction.EAST
import io.antarescircuit.jabbah.base.geom.Direction.WEST
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.draw.drawable.Mirrorable
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.RotationDisplayStrategy
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.HIDE
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL
import io.antarescircuit.jabbah.graph.view.vertice.AbstractRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.vertice.AbstractVerticeView
import io.antarescircuit.model.arithmetic.ArithmeticComponent

abstract class AbstractArithmeticView<T : ArithmeticComponent>(
    styleProvider: StyleProvider,
    model: T,
    mnemonic: String,
) : OrientableRectangularVerticeView<T>(styleProvider, model) {

    private val label = Label(
        font = styleProvider.getStyle(StyleType.TEXT).font,
        text = mnemonic,
        rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
        horizontalAlignment = HorizontalAlignment.CENTER,
        verticalAlignment = VerticalAlignment.CENTER,
    )

    var bitWidth: BitWidth
        get() = model.bitWidth
        set(value) {
            model.bitWidth = value
        }

    /** ---- Life cycle */

    init {
        modelExchanged(null)
    }

    override fun modelExchanged(oldModel: T?) {
        super.modelExchanged(oldModel)

        val (inputs, outputs) = model.getPorts().filterIsInstance<DigitalPort>().partition { it.portType.isInput }
        val unary = inputs.size == 1
        val labelPosition = if (unary) HIDE else INTERNAL
        inputs.forEachIndexed { index, port ->
            addPortView(DigitalPortView(styleProvider, port, LENGTH, hInt(4 * index), WEST, labelPosition))
        }
        val right = LENGTH + wInt(8)
        val spacing = if (outputs.size == 3) 4 else 8
        outputs.forEachIndexed { index, port ->
            addPortView(DigitalPortView(styleProvider, port, right, hInt(spacing * index), EAST, labelPosition))
        }

        if (unary) {
            setBounds(LENGTH.toDouble(), -h(3), w(8), h(6))
            label.location = Point2D(LENGTH + w(4), 0.0)
        } else {
            setBounds(LENGTH.toDouble(), -h(2), w(8), h(12))
            label.location = Point2D(LENGTH + w(4), h(2))
        }
        if (isHorizontallyMirrored) mirrorHorizontally(location.x)
        if (isVerticallyMirrored) mirrorVertically(location.y)
    }

    /** ---- [Mirrorable] */

    override val canMirror: Boolean get() = true

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        label.location = label.location.mirrorHorizontally(x - location.x)
    }

    override fun mirrorVertically(y: Double) {
        super.mirrorVertically(y)
        label.location = label.location.mirrorVertically(y - location.y)
    }

    /** ---- [AbstractVerticeView] */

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

    /** ---- [AbstractRectangularVerticeView] */

    override fun rotationChanged(newRotation: Rotation) {
        super.rotationChanged(newRotation)
        label.ownerRotation = rotation
    }
}
