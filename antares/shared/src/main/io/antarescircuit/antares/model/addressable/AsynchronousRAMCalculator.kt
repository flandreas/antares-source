package io.antarescircuit.antares.model.addressable

import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.IssueSeverity
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator

/**
 * A [VerticeCalculator] for [AsynchronousRAM]. It calculates the whole state from the current input
 * levels, regardless of which input changed.
 */
class AsynchronousRAMCalculator : VerticeCalculator<AsynchronousRAM> {

    override fun calculate(vertice: AsynchronousRAM, data: GraphActorData, signalHandler: SignalHandler) {
        val chipEnable = vertice.getChipEnableInput().getIncomingSignal().level()
        val writeEnable = vertice.getWriteEnableInput().getIncomingSignal().level()
        val address = vertice.getAddressInput().getIncomingSignal()?.toMemoryAddress()

        if (chipEnable == false && address != null) {
            vertice.currentSelectedAddress = address
        }

        if (chipEnable == false && writeEnable == false) {
            write(vertice, address, signalHandler)
        } else {
            vertice.isWriting = false
        }

        if (vertice.isOutputEnabled) {
            vertice.setDataOutput(vertice.cellSignal(address), signalHandler)
        } else {
            vertice.setDataOutput(null, signalHandler)
        }
    }

    private fun write(ram: AsynchronousRAM, address: Int?, signalHandler: SignalHandler) {
        if (!ram.isWriting) {
            ram.isWriting = true
            ram.writeAddress = address
            ram.isAddressChangeReported = false
        } else if (address != ram.writeAddress && !ram.isAddressChangeReported) {
            ram.isAddressChangeReported = true
            reportAddressChange(ram, ram.writeAddress, address, signalHandler)
        }

        val value = ram.getDataPort().getIncomingSignal()?.toLong()
        if (address != null && value != null && ram.read(address) != value) {
            ram.write(address, value, signalHandler)
        }
    }

    private fun reportAddressChange(ram: AsynchronousRAM, from: Int?, to: Int?, signalHandler: SignalHandler) {
        BaseModule.eventBus.post(IssueImpl(
            IssueSeverity.Warning,
            Translations.getString("antares.asynchronousRam.addressChangedWhileWriting.name"),
            Translations.getString(
                "antares.asynchronousRam.addressChangedWhileWriting.desc",
                formatAddress(from),
                formatAddress(to),
                signalHandler.executionTime.toString(),
            ),
            "${ram.type} (ID ${ram.id})",
            null,
        ))
    }

    private fun formatAddress(address: Int?): String = address?.let { "0x" + it.toString(16).uppercase() } ?: "?"
}
