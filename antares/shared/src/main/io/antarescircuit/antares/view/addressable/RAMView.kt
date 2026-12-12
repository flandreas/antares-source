package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.model.addressable.RAM
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.ControlView

/** The view of the deprecated [RAM]. */
class RAMView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    eventBus: EventBus = BaseModule.eventBus,
    model: RAM = RAM()
) : AbstractRAMView<RAM>(styleProvider, eventBus, model) {

    companion object {
        const val PROP_ICON_PATH = "io.antarescircuit.antares.view.addressable.RAMView.iconPath"
    }

    override val bottomPorts: List<Pair<DigitalPort, Int>>
        get() = listOfNotNull(
            model.getClockInput()?.let { it to 6 },
            model.getChipSelectInput() to 10,
            model.getWriteInput() to 14,
            model.getClearInput() to 18,
        )

    init {
        modelExchanged(null)
    }

    /** ---- UI properties */

    @Suppress("unused")
    var hasClock: Boolean
        get() = model.hasClock
        set(value) {
            changePorts { model.hasClock = value }
        }

    @Suppress("unused")
    var separateDataPorts: Boolean
        get() = model.separateDataPorts
        set(value) {
            if (value != model.separateDataPorts) {
                changePorts { model.separateDataPorts = value }
            }
        }

    /** ---- [ControlViewSource] */

    override fun createControlView(): ControlView<RAM> {
        val clone = RAMView(styleProvider, model = model)
        clone.isShowPortViews = false
        copyControlViewProperties(this, clone)
        return clone
    }
}
