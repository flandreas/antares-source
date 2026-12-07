package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.model.addressable.RAM
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.ControlView
import io.antarescircuit.jabbah.graph.view.ControlViewSource

class RAMView(
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	eventBus: EventBus = BaseModule.eventBus,
	model: RAM = RAM()
) : AbstractAddressableView<RAM>(styleProvider, eventBus, model),
	ControlViewSource<RAM>
{
	companion object {
		const val CLOCK_PORT_X_FACTOR = 6
		const val CS_PORT_X_FACTOR = 10
		const val WRITE_PORT_X_FACTOR = 14
		const val CLEAR_PORT_X_FACTOR = 18

		const val PROP_ICON_PATH = "io.antarescircuit.antares.view.addressable.RAMView.iconPath"
	}

	override fun modelExchanged(oldModel: RAM?) {
		super.modelExchanged(oldModel)

		val addressPV = DigitalPortView(
			styleProvider = styleProvider,
			port = model.getAddressInput(),
			direction = Direction.WEST)
		addressPV.setLocation(addressPV.length, 0)
		addPortView(addressPV)

		val dataPV = DigitalPortView(
			styleProvider = styleProvider,
			port = model.getDataPort(),
			direction = Direction.EAST)
		dataPV.setLocation(dataPV.length + MIN_WIDTH, 0)
		addPortView(dataPV)

		if (model.hasClock) {
			val clockPV = DigitalPortView(
				styleProvider = styleProvider,
				port = model.getClockInput()!!,
				direction = Direction.SOUTH)
			clockPV.setLocation(clockPV.length + CLOCK_PORT_X_FACTOR * Look.GRID, MIN_HEIGHT / 2)
			addPortView(clockPV)
		}

		if (model.separateDataPorts) {
			val dataInputPV = DigitalPortView(
				styleProvider = styleProvider,
				port = model.getDataInput()!!,
				direction = Direction.WEST)
			dataInputPV.setLocation(dataInputPV.length, 0)
			addPortView(dataInputPV)
		}

		val csPV = DigitalPortView(
			styleProvider = styleProvider,
			port = model.getChipSelectInput(),
			direction = Direction.SOUTH)
		csPV.setLocation(csPV.length + CS_PORT_X_FACTOR * Look.GRID, MIN_HEIGHT / 2)
		addPortView(csPV)

		val writePV = DigitalPortView(
			styleProvider = styleProvider,
			port = model.getWriteInput(),
			direction = Direction.SOUTH)
		writePV.setLocation(writePV.length + WRITE_PORT_X_FACTOR * Look.GRID, MIN_HEIGHT / 2)
		addPortView(writePV)

		val clearPV = DigitalPortView(
			styleProvider = styleProvider,
			port = model.getClearInput(),
			direction = Direction.SOUTH)
		clearPV.setLocation(clearPV.length + CLEAR_PORT_X_FACTOR * Look.GRID, MIN_HEIGHT / 2)
		addPortView(clearPV)

		label.text = buildLabelText()
		contentsView = AddressableContentsView(
			addressable = model,
			rowsCount = contentRowsCount,
			columnsCount = contentColumnsCount,
			showDisassembler = false)

		updateGeometry()
	}

	init {
		modelExchanged(null)
	}

	/** ---- UI properties */

	@Suppress("unused")
	var hasClock: Boolean
		get() = model.hasClock
		set(value) {
			invalidate()
			model.hasClock = value
			modelExchanged(model)
			updateGeometry()
			invalidate()
			validate()
		}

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
	var dataSource: String?
		get() = model.dataSource
		set(value) {
			model.dataSource = value
		}

	@Suppress("unused")
	var separateDataPorts: Boolean
		get() = model.separateDataPorts
		set(value) {
			if (value != model.separateDataPorts) {
				invalidate()
				model.separateDataPorts = value
				modelExchanged(model)
				updateGeometry()
				invalidate()
				validate()
			}
		}

	/** ---- [ControlViewSource] */

	override val controlId: String
		get() {
			// Don't use GraphElementView#getId() as part of the controlId, because that one might be changed
			// when ControlViews (event as part of a wrapping Component) are added to a Drawing
			return "ram:" + model.id
		}

	override val iconPath: String get() = BaseModule.properties.getString(ROMView.PROP_ICON_PATH)

	override fun createControlView(): ControlView<RAM> {
		val clone = RAMView(styleProvider, model = model)
		clone.isShowPortViews = false
		copyControlViewProperties(this, clone)
		return clone
	}

	/** ---- [AbstractAddressableView] */

	override fun updatePortViewPositions() {
		if (model.hasClock) {
			getPortView(model.getClockInput()!!)!!.setLocation(x + CLOCK_PORT_X_FACTOR * Look.GRID.toDouble(), height / 2)
		}
		if (model.separateDataPorts) {
			val pv = getPortView(model.getDataInput()!!)!!
			pv.setLocation(pv.unconnectedLength, 4 * Look.GRID)
		}
		getPortView(model.getChipSelectInput())!!.setLocation(x + CS_PORT_X_FACTOR * Look.GRID.toDouble(), height / 2)
		getPortView(model.getWriteInput())!!.setLocation(x + WRITE_PORT_X_FACTOR * Look.GRID.toDouble(), height / 2)
		getPortView(model.getClearInput())!!.setLocation(x + CLEAR_PORT_X_FACTOR * Look.GRID.toDouble(), height / 2)
	}
}