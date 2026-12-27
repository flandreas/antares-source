package io.antarescircuit.antares.view.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.FlipFlop
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.antares.view.signal.DigitView
import io.antarescircuit.jabbah.base.geom.Direction.EAST
import io.antarescircuit.jabbah.base.geom.Direction.NORTH
import io.antarescircuit.jabbah.base.geom.Direction.SOUTH
import io.antarescircuit.jabbah.base.geom.Direction.WEST
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.drawable.Mirrorable
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.AbstractPortView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.HIDE
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL
import io.antarescircuit.jabbah.graph.view.vertice.AbstractVerticeView

abstract class AbstractFlipFlopView<T: FlipFlop>(
    styleProvider: StyleProvider,
    model: T
) : OrientableRectangularVerticeView<T>(styleProvider, model) {

    /**
     * Displays the state of the [FlipFlop] during simulation.
     * The x,y position is manually fine-tuned to avoid overlap with [DigitalPortView] labels.
     */
    private val digitView = DigitView(
        DigitalSignalRepresentation.BINARY,
        0,
        LENGTH + w(2.6),
        h(4.7),
        drawBorder = false
    )

    /** ---- UI bean properties */

    var usePresetClear: Boolean
        get() = model.usePresetClear
        set(value) {
            if (value != model.usePresetClear) {
                model.usePresetClear = value
                updateUsePresetClearVisibility()
            }
        }

    var masterSlave: Boolean
        get() = model.masterSlave
        set(value) {
            if (value != model.masterSlave) {
                model.masterSlave = value
                updateOutputPortLabelPositions()
            }
        }

    var trigger: Trigger?
        get() = model.trigger
        set(value) {
            model.trigger = value
            // Model might have cleared masterSlave property
            updateTriggerVisibility()
            // Model might have reset usePresetClear (if trigger is set to null)
            updateUsePresetClearVisibility()
            updateOutputPortLabelPositions()
        }

    @Suppress("unused") // Reflection
    var triggerLogic: Logic
        get() = model.triggerLogic
        set(value) {
            model.triggerLogic = value
        }

    @Suppress("unused") // Reflection
    var presetLogic: Logic
        get() = model.presetLogic
        set(value) {
            model.presetLogic = value
        }

    @Suppress("unused") // Reflection
    var clearLogic: Logic
        get() = model.clearLogic
        set(value) {
            model.clearLogic = value
        }

    /** ---- Life cycle */

    init {
        // Origin is at the top-most input to the left side
        setBounds(LENGTH.toDouble(), -h(2), w(8), h(12))
    }

    protected abstract fun createPortViews()

    override fun modelExchanged(oldModel: T?) {
        super.modelExchanged(oldModel)
        createPortViews()
        mirrorNewPortViews()
        updateUsePresetClearVisibility()
        updateTriggerVisibility()
        updateOutputPortLabelPositions()
    }

    protected fun createOutputAndPresetClearPortViews() {
        // Q
        addPortView(DigitalPortView(
            styleProvider,
            model.qOutput,
            LENGTH + wInt(8),
            0,
            EAST,
            INTERNAL
        ))

        // !Q
        addPortView(DigitalPortView(
            styleProvider,
            model.qNegOutput,
            LENGTH + wInt(8),
            hInt(8),
            EAST,
            outputPortLabelPosition
        ))

        //C
        addPortView(DigitalPortView(
            styleProvider,
            model.triggerInput,
            LENGTH,
            hInt(4),
            WEST,
            outputPortLabelPosition
        ))

        // Preset
        addPortView(DigitalPortView(
            styleProvider,
            model.presetInput,
            LENGTH + wInt(4),
            -hInt(2),
            NORTH,
            INTERNAL
        ))

        // Clear
        addPortView(DigitalPortView(
            styleProvider,
            model.clearInput,
            LENGTH + wInt(4),
            hInt(10),
            SOUTH,
            INTERNAL
        ))
    }

    /** ---- [Mirrorable] */

    override val canMirror: Boolean get() = true

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        val left = 2 * (x - location.x) - digitView.bounds.maxX
        digitView.setBounds(left, digitView.y, digitView.width, digitView.height)
    }

    override fun mirrorVertically(y: Double) {
        super.mirrorVertically(y)
        val top = 2 * (y - location.y) - digitView.bounds.maxY
        digitView.setBounds(digitView.x, top, digitView.width, digitView.height)
    }

    /** ---- [AbstractVerticeView] */

    override fun handleStateChanged(event: GraphElementEvent) {
        super.handleStateChanged(event)
        if (event.signalHandler != null) {
            invalidate()
            digitView.setSignal(model.qOutput.dominantSignal)
            validate()
        }
    }

    override fun drawImpl(context: DrawContext) {
        if (shadow) {
            DropShadow.draw(context, transparency) {
                context.g.fill(bounds)
            }
        }

        drawImplBeforeBorder(context)
        drawShape(context, getApplicableForegroundColor(context), getApplicableBackgroundColor(context))
        drawImplAfterBorder(context)

        if (context.castedAppContext<GraphApplicationContext>()!!.showNetState) {
            digitView.draw(context)
        }
    }

    private fun drawShape(context: DrawContext, foregroundColor: Color, backgroundColor: Color) {
        context.g.color = backgroundColor
        context.g.fill(bounds)
        context.g.stroke = stroke
        context.g.color = foregroundColor
        context.g.draw(bounds)
    }

    private fun updateUsePresetClearVisibility() {
        invalidate()

        getPortView(model.presetInput)!!.visible = usePresetClear
        getPortView(model.clearInput)!!.visible = usePresetClear

        invalidate()
        validate()
        update()
    }

    private fun updateTriggerVisibility() {
        invalidate()

        getPortView(model.triggerInput)!!.visible = trigger != null

        invalidate()
        validate()
        update()
    }

    private val outputPortLabelPosition: PortLabelPosition get() =
        if (masterSlave) HIDE else INTERNAL

    private fun updateOutputPortLabelPositions() {
        invalidate()

        (getPortView(model.qOutput) as AbstractPortView).portLabelPosition = outputPortLabelPosition
        (getPortView(model.qNegOutput) as AbstractPortView).portLabelPosition = outputPortLabelPosition

        validate()
    }
}