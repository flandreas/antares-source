package io.antarescircuit.antares.view.plexer

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.plexer.AbstractPlexer
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.geom.Direction.*
import io.antarescircuit.jabbah.base.geom.Path
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.drawable.Mirrorable
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.HIDE
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL
import io.antarescircuit.jabbah.graph.view.vertice.AbstractVerticeView

abstract class AbstractPlexerView<T : AbstractPlexer>(
    styleProvider: StyleProvider,
    model: T,
) : OrientableRectangularVerticeView<T>(styleProvider, model) {

    // Reflect local x coordinates about the common pin, which stays at the grid origin.
    private val commonOnLeft: Boolean get() = model.commonPort.portType.isInput != isHorizontallyMirrored
    private fun localX(x: Int): Int = if (commonOnLeft) -x else x
    private fun localY(y: Int): Int = if (isVerticallyMirrored) -y else y
    private val controlDirection get() = if (isVerticallyMirrored) NORTH else SOUTH

    companion object {
        private const val BRANCH_INSET = 4
        private const val SLOPE_RUN = 3
        private val WIDTH = wInt(9)
    }

    private lateinit var shapePath: Path

    private val branchSpacing: Int
        get() = if (selectorBitsCount.count > 2) 2 else 4

    /** ---- UI bean properties */

    var bitWidth: BitWidth
        get() = model.bitWidth
        set(value) {
            if (value != model.bitWidth) {
                invalidate()
                model.bitWidth = value
                invalidate()
                validate()
            }
        }

    var selectorBitsCount: PortCount
        get() = model.selectorBitsCount
        set(value) {
            if (value != model.selectorBitsCount) {
                invalidate()
                model.selectorBitsCount = value
                updateGeometry()
                updatePortViews()
                invalidate()
            }
        }

    var useEnablePort: Boolean
        get() = model.useEnablePort
        set(value) {
            if (value != model.useEnablePort) {
                invalidate()
                model.useEnablePort = value
                updateEnableVisibility()
            }
        }

    var enableLogic: Logic
        get() = model.enableLogic
        set(value) {
            model.enableLogic = value
        }

    /** ---- Life cycle */

    init {
        modelExchanged(null)
    }

    override fun modelExchanged(oldModel: T?) {
        super.modelExchanged(oldModel)
        updateGeometry()
        createPortViews()
    }

    private fun createPortViews() {
        // Grid snapping uses the first port. Keep the common pin at the local origin.
        addPortView(DigitalPortView(
            styleProvider,
            model.commonPort,
            localX(-LENGTH),
            0,
            if (commonOnLeft) WEST else EAST,
            INTERNAL,
        ))

        // Selector
        addPortView(DigitalPortView(
            styleProvider,
            model.selector,
            0,
            0,
            controlDirection,
            INTERNAL,
        ))

        // Enable
        addPortView(DigitalPortView(
            styleProvider,
            model.enable,
            0,
            0,
            controlDirection,
            INTERNAL,
        ))

        updatePortViews()
    }

    private fun updatePortViews() {
        // Create new numbered port views
        removeLastPortViews(3)

        var pY = bounds.yInt + hInt(BRANCH_INSET)
        model.branchPorts.forEachIndexed { index, port ->
            addPortView(DigitalPortView(
                styleProvider,
                port,
                localX(-LENGTH - widthInt),
                localY(pY),
                if (commonOnLeft) EAST else WEST,
                if (index == 0) INTERNAL else HIDE,
            ))
            pY += hInt(branchSpacing)
        }

        // Measure from the tall edge towards the common port.
        fun controlLocation(step: Int) = Point2D(
            localX(-LENGTH - WIDTH + wInt(SLOPE_RUN * step)),
            localY(bounds.maxY.toInt() - hInt(step)),
        )
        getPortView(model.selector)!!.location = controlLocation(1)
        with(getPortView(model.enable)!!) {
            location = controlLocation(2)
            visible = useEnablePort
        }
    }

    /** ---- [Mirrorable] */

    override val canMirror: Boolean get() = true

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        shapePath.mirrorHorizontally(x - location.x)
    }

    /** ---- [AbstractVerticeView] */

    override val showsStateAtAnySpeed: Boolean get() = false

    override fun drawImpl(context: DrawContext) {
        if (shadow) {
            DropShadow.draw(context, transparency) {
                context.g.fill(shapePath)
            }
        }

        drawImplBeforeBorder(context)
        drawShape(context, getApplicableForegroundColor(context), getApplicableBackgroundColor(context))
        if (context.castedAppContext<GraphApplicationContext>()?.showNetState == true) {
            model.selectedPort?.let { branch ->
                val common = model.commonPort.name!!
                if (model.commonPort.portType.isInput) {
                    drawDataFlow(common, branch.name!!, context)
                } else {
                    drawDataFlow(branch.name!!, common, context)
                }
            }
        }
        drawImplAfterBorder(context)
    }

    override fun drawSelected(context: DrawContext) {
        draw(context) {
            super.drawImpl(it)
            it.g.stroke = stroke
            it.g.color = getApplicableForegroundColor(it)
            it.g.draw(shapePath)
        }
    }

    private fun drawShape(context: DrawContext, foregroundColor: Color, backgroundColor: Color) {
        context.g.color = backgroundColor
        context.g.fill(shapePath)
        context.g.stroke = stroke
        context.g.color = foregroundColor
        context.g.draw(shapePath)
    }

    /** ---- [AbstractPlexerView] */

    /**
     * Calculates the required size of the geometry depending on the [AbstractPlexer] model.
     * Creating the numbered ports requires this geometry and must therefore be done afterward.
     */
    private fun updateGeometry() {
        val heightUnits = branchSpacing * (model.branchPorts.size - 1) + 2 * BRANCH_INSET
        val tallX = localX(-LENGTH - WIDTH)
        val shortX = localX(-LENGTH)
        setBounds(minOf(tallX, shortX), -hInt(heightUnits / 2), WIDTH, hInt(heightUnits))
        val inset = bounds.width / SLOPE_RUN
        shapePath = System.createPath()
            .moveTo(tallX.toDouble(), bounds.minY)
            .lineTo(shortX.toDouble(), bounds.minY + inset)
            .lineTo(shortX.toDouble(), bounds.maxY - inset)
            .lineTo(tallX.toDouble(), bounds.maxY)
            .close()
    }

    private fun updateEnableVisibility() {
        invalidate()

        getPortView(model.enable)!!.visible = useEnablePort

        invalidate()
        validate()
        update()
    }
}
