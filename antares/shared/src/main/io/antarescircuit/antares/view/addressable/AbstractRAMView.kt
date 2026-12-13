package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.model.addressable.AbstractRAM
import io.antarescircuit.antares.model.addressable.RAM
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.edit.properties.FilePath
import io.antarescircuit.jabbah.graph.view.ControlViewSource

/**
 * Base view of the writable memories: A and an optional DI on the left, D on the right and
 * the control inputs at the bottom.
 */
abstract class AbstractRAMView<T : AbstractRAM<T>>(
    styleProvider: StyleProvider,
    eventBus: EventBus,
    model: T,
) : AbstractAddressableView<T>(styleProvider, eventBus, model),
    ControlViewSource<T> {

    /** The control inputs at the bottom, each with its x position in grid units. */
    protected abstract val bottomPorts: List<Pair<DigitalPort, Int>>

    override fun modelExchanged(oldModel: T?) {
        super.modelExchanged(oldModel)

        val addressPV = DigitalPortView(styleProvider = styleProvider, port = model.getAddressInput(), direction = Direction.WEST)
        addressPV.setLocation(addressPV.length, 0)
        addPortView(addressPV)

        val dataPV = DigitalPortView(styleProvider = styleProvider, port = model.getDataPort(), direction = Direction.EAST)
        dataPV.setLocation(dataPV.length + MIN_WIDTH, 0)
        addPortView(dataPV)

        model.getDataInput()?.let {
            val dataInputPV = DigitalPortView(styleProvider = styleProvider, port = it, direction = Direction.WEST)
            dataInputPV.setLocation(dataInputPV.length, 0)
            addPortView(dataInputPV)
        }

        for ((port, xFactor) in bottomPorts) {
            val pv = DigitalPortView(styleProvider = styleProvider, port = port, direction = Direction.SOUTH)
            pv.setLocation(pv.length + xFactor * Look.GRID, MIN_HEIGHT / 2)
            addPortView(pv)
        }

        label.text = buildLabelText()
        contentsView = AddressableContentsView(
            addressable = model,
            rowsCount = contentRowsCount,
            columnsCount = contentColumnsCount,
            showDisassembler = false)

        updateGeometry()
    }

    /** Applies [change] to the model's ports and rebuilds the port views. */
    protected fun changePorts(change: () -> Unit) {
        invalidate()
        change()
        modelExchanged(model)
        updateGeometry()
        invalidate()
        validate()
    }

    /** ---- UI properties */

    @Suppress("unused")
    var nonVolatile: Boolean
        get() = model.nonVolatile
        set(value) {
            model.nonVolatile = value
        }

    @Suppress("unused")
    var loadDataSource: Boolean
        get() = model.loadDataSource
        set(value) {
            model.loadDataSource = value
        }

    @Suppress("unused")
    var dataSource: FilePath?
        get() = model.dataSource?.let(::FilePath)
        set(value) {
            model.dataSource = value?.path
        }

    /** ---- [ControlViewSource] */

    override val controlId: String
        get() {
            // Don't use GraphElementView#getId() as part of the controlId, because that one might be changed
            // when ControlViews (event as part of a wrapping Component) are added to a Drawing
            return "ram:" + model.id
        }

    override val iconPath: String get() = BaseModule.properties.getString(ROMView.PROP_ICON_PATH)

    /** ---- [AbstractAddressableView] */

    override val labelType: String get() = RAM.TYPE

    override fun updatePortViewPositions() {
        model.getDataInput()?.let {
            val pv = getPortView(it)!!
            pv.setLocation(pv.unconnectedLength, 4 * Look.GRID)
        }
        for ((port, xFactor) in bottomPorts) {
            getPortView(port)!!.setLocation(x + xFactor * Look.GRID.toDouble(), height / 2)
        }
    }
}
