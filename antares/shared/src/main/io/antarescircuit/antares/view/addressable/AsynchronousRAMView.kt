package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.model.addressable.AsynchronousRAM
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.graph.view.ControlView

class AsynchronousRAMView(
    styleProvider: StyleProvider = DrawStyleModule.styleProvider,
    eventBus: EventBus = BaseModule.eventBus,
    model: AsynchronousRAM = AsynchronousRAM(),
) : AbstractRAMView<AsynchronousRAM>(styleProvider, eventBus, model) {

    override val bottomPorts: List<Pair<DigitalPort, Int>>
        get() = listOf(
            model.getChipEnableInput() to 6,
            model.getOutputEnableInput() to 10,
            model.getWriteEnableInput() to 14,
        )

    /** Wide enough for the label, e.g. "RAM (Asynchronous) 64Ki x 16". */
    override val minWidth: Int get() = WIDE_WIDTH

    init {
        modelExchanged(null)
    }

    /** ---- [ControlViewSource] */

    override fun createControlView(): ControlView<AsynchronousRAM> {
        val clone = AsynchronousRAMView(styleProvider, model = model)
        clone.isShowPortViews = false
        copyControlViewProperties(this, clone)
        return clone
    }
}
