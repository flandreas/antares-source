package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.model.addressable.SynchronousRAM
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.ControlView

class SynchronousRAMView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    eventBus: EventBus = BaseModule.eventBus,
    model: SynchronousRAM = SynchronousRAM(),
) : AbstractRAMView<SynchronousRAM>(styleProvider, eventBus, model) {

    override val bottomPorts: List<Pair<DigitalPort, Int>>
        get() = listOf(
            model.getClockInput() to 6,
            model.getChipSelectInput() to 10,
            model.getWriteInput() to 14,
        )

    /** Wide enough for the label, e.g. "RAM (Asynchronous) 64Ki x 16". */
    override val minWidth: Int get() = WIDE_WIDTH

    init {
        modelExchanged(null)
    }

    /** ---- UI properties */

    @Suppress("unused")
    var separateDataPorts: Boolean
        get() = model.separateDataPorts
        set(value) {
            if (value != model.separateDataPorts) {
                changePorts { model.separateDataPorts = value }
            }
        }

    /** ---- [ControlViewSource] */

    override fun createControlView(): ControlView<SynchronousRAM> {
        val clone = SynchronousRAMView(styleProvider, model = model)
        clone.isShowPortViews = false
        copyControlViewProperties(this, clone)
        return clone
    }
}
