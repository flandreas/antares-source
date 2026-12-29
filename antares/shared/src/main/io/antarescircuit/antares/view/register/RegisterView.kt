package io.antarescircuit.antares.view.register

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.OutputAnnotation.NONE
import io.antarescircuit.antares.model.register.Register
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation.HEXADECIMAL
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.antares.view.signal.NumberView
import io.antarescircuit.jabbah.base.geom.Direction.*
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.draw.drawable.Mirrorable
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.RotationDisplayStrategy
import io.antarescircuit.jabbah.edit.model.text.Translatable
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.port.AbstractPortView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.HIDE
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition.INTERNAL
import io.antarescircuit.jabbah.graph.view.vertice.AbstractVerticeView
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class RegisterView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    model: Register = Register()
) : OrientableRectangularVerticeView<Register>(styleProvider, model) {

    companion object {
        private const val LABEL_INSET_Y = Look.SCALE / 2
    }

    private val label = Label(
        font = styleProvider.getStyle(StyleType.TEXT).font,
        text = "REG",
        rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
        horizontalAlignment = HorizontalAlignment.CENTER,
        verticalAlignment = labelVerticalAlignment
    )

    /** Lazy initialized. */
    private var numberView: NumberView? = null

    /** Set when [numberView] is created and checked if it fits into the bounds without overlaps. */
    private var showNumberView: Boolean = false

    private val labelVerticalAlignment: VerticalAlignment get() = when (isVerticallyMirrored) {
        true -> VerticalAlignment.BOTTOM
        false -> VerticalAlignment.TOP
    }

    /** ---- UI bean properties */

    var bitWidth: BitWidth
        get() = model.bitWidth
        set(value) {
            invalidate()
            model.bitWidth = value
            clearNumberView()
        }

    @Suppress("unused") // Reflection
    var clockLogic: Logic
        get() = model.clockLogic
        set(value) {
            model.clockLogic = value
        }

    @Suppress("unused") // Reflection
    var writeEnableLogic: Logic
        get() = model.writeEnableLogic
        set(value) {
            model.writeEnableLogic = value
        }

    @Suppress("unused") // Reflection
    var outputEnableLogic: Logic
        get() = model.outputEnableLogic
        set(value) {
            model.outputEnableLogic = value
        }

    @Suppress("unused") // Reflection
    var clearLogic: Logic
        get() = model.clearLogic
        set(value) {
            model.clearLogic = value
        }

    @Suppress("unused") // Reflection
    var useOutputEnable: Boolean
        get() = model.useOutputEnable
        set(value) {
            model.useOutputEnable = value
            updateOutputEnableVisibility()
            updateOutputLabelPosition()
        }

    var masterSlave: Boolean
        get() = model.masterSlave
        set(value) {
            model.masterSlave = value
            updateOutputLabelPosition()
        }

    var signalRepresentation: DigitalSignalRepresentation = HEXADECIMAL
        set(value) {
            if (field != value) {
                field = value
                clearNumberView()
            }
        }

    var text: Translatable? = null
        set(value) {
            if (field != value) {
                field = value
                label.text = if (value == null || value.isEmpty) {
                    "REG"
                } else {
                    value.getTranslation()
                }
            }
        }

    /** ---- Life cycle */

    init {
        updateGeometry()
        modelExchanged(null)
    }

    override fun modelExchanged(oldModel: Register?) {
        super.modelExchanged(oldModel)
        createPortViews()
        mirrorNewPortViews()
        clearNumberView()
        updateOutputEnableVisibility()
        updateOutputLabelPosition()
    }

    private fun createPortViews() {
        // Data input
        addPortView(DigitalPortView(
            styleProvider,
            model.dataInput,
            LENGTH,
            0,
            WEST,
            INTERNAL
        ))

        // Data output
        addPortView(DigitalPortView(
            styleProvider,
            model.dataOutput,
            LENGTH + wInt(22),
            hInt(2),
            EAST,
            INTERNAL
        ))

        // Clock
        addPortView(DigitalPortView(
            styleProvider,
            model.clock,
            LENGTH,
            hInt(4),
            WEST,
            INTERNAL
        ))

        // Input enable
        addPortView(DigitalPortView(
            styleProvider,
            model.writeEnable,
            LENGTH + wInt(5),
            hInt(6),
            SOUTH,
            INTERNAL
        ))

        // Output enable
        addPortView(DigitalPortView(
            styleProvider,
            model.outputEnable,
            LENGTH + wInt(9),
            hInt(6),
            SOUTH,
            INTERNAL
        ))

        // Clear
        addPortView(DigitalPortView(
            styleProvider,
            model.clear,
            LENGTH + wInt(13),
            hInt(6),
            SOUTH,
            INTERNAL
        ))
    }

    /** ---- [Storable] */

    override fun read(reader: StoreReader) {
        super.read(reader)
        reader.readOptionalString("representation")?.let { signalRepresentation  = DigitalSignalRepresentation.withName(it) }
        if (reader.hasElement("text")) {
            text = TranslatableText(reader.readStorables("text"))
        }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (signalRepresentation != HEXADECIMAL) {
            writer.writeString("representation", signalRepresentation.customName)
        }
        text?.let {
            if (it.isNotEmpty) {
                writer.writeStorables("text", it.allTranslations())
            }
        }
    }

    /** ---- [Component] */

    override fun rotationChanged(newRotation: Rotation) {
        super.rotationChanged(newRotation)
        label.ownerRotation = rotation
    }

    /** ---- [Mirrorable] */

    override val canMirror: Boolean get() = true

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        label.location = label.location.mirrorHorizontally(x - location.x)
        numberView?.let { positionNumberView(it) }
    }

    override fun mirrorVertically(y: Double) {
        super.mirrorVertically(y)
        label.location = label.location.mirrorVertically(y - location.y)
        label.verticalAlignment = labelVerticalAlignment
        numberView?.let { positionNumberView(it) }
    }

    /** ---- [AbstractVerticeView] */

    override fun handleStateChanged(event: GraphElementEvent) {
        super.handleStateChanged(event)
        if (event.signalHandler != null) {
            numberView?.setSignal(model.storedValue)
        }
    }

    // TODO: Refactor - This is basically the same as in AbstractFlipFlopView. Can this be generalized?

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
            ensureNumberView()
            if (showNumberView) {
                numberView!!.draw(context)
            }
        }
    }

    private fun drawShape(context: DrawContext, foregroundColor: Color, backgroundColor: Color) {
        context.g.color = backgroundColor
        context.g.fill(bounds)
        context.g.stroke = stroke
        context.g.color = foregroundColor
        context.g.draw(bounds)

        label.draw(context)
    }

    /** ---- [RegisterView] */

    private fun updateGeometry() {
        // Origin is at the connection point of the D input port
        setBounds(LENGTH.toDouble(), -h(2), w(22), h(8))
        label.location = Point2D(x + width / 2.0, bounds.minY + LABEL_INSET_Y)
    }

    private fun updateOutputEnableVisibility() {
        invalidate()
        getPortView(model.outputEnable)!!.visible = model.useOutputEnable
        invalidate()
        validate()
        update()
    }

    private fun updateOutputLabelPosition() {
        (getPortView(model.dataOutput) as AbstractPortView).portLabelPosition = if (model.dataOutput.outputAnnotation == NONE) {
            INTERNAL
        } else {
            HIDE
        }
    }

    private fun clearNumberView() {
        numberView = null
    }

    private fun ensureNumberView(): NumberView {
        if (numberView == null) {
            createNumberView()
        }
        return numberView!!
    }

    private fun createNumberView() {
        numberView = NumberView(signalRepresentation, bitWidth, false).also { view ->
            view.setSignal(model.storedValue)
            positionNumberView(view)
            showNumberView = view.widthInt < widthInt - 30
        }
    }

    private fun positionNumberView(view: NumberView) {
        view.location = Point2D(
            bounds.centerX - view.width / 2,
            if (isVerticallyMirrored) bounds.maxY - 16.0 - view.height else bounds.minY + 16.0,
        )
    }
}