package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator

/**
 * A [VerticeCalculator] for [SynchronousRAM]. A rising clock edge reads or writes with the inputs
 * sampled at the edge; the data output follows the output register and the current CS and WR.
 */
class SynchronousRAMCalculator : VerticeCalculator<SynchronousRAM> {

    override fun calculate(vertice: SynchronousRAM, data: GraphActorData, signalHandler: SignalHandler) {
        val clock = vertice.getClockInput()
        if (!signalHandler.isInitializationEvent && data.changedPort === clock &&
            data.getSignal<DigitalSignal>(clock.portId).level() == true
        ) {
            clockEdge(vertice, data, signalHandler)
        }
        updateOutput(vertice, signalHandler)
    }

    private fun clockEdge(ram: SynchronousRAM, data: GraphActorData, signalHandler: SignalHandler) {
        val chipSelect = data.getSignal<DigitalSignal>(ram.getChipSelectInput().portId).level()
        if (chipSelect == false) {
            return
        }
        val write = data.getSignal<DigitalSignal>(ram.getWriteInput().portId).level()
        val address = data.getSignal<DigitalSignal>(ram.getAddressInput().portId)?.toMemoryAddress()
        if (chipSelect == null || write == null || address == null) {
            ram.outputRegister = null
            return
        }
        ram.currentSelectedAddress = address
        if (write) {
            val value = data.getSignal<DigitalSignal>(ram.getEffectiveDataInput().portId)
            val longValue = value?.toLong()
            if (longValue != null) {
                ram.write(address, longValue, signalHandler)
            }
            ram.outputRegister = value?.takeIf { longValue != null }
        } else {
            ram.outputRegister = ram.cellSignal(address)
        }
    }

    private fun updateOutput(ram: SynchronousRAM, signalHandler: SignalHandler) {
        if (ram.separateDataPorts || ram.isOutputEnabled) {
            ram.setDataOutput(ram.outputRegister, signalHandler)
        } else {
            ram.setDataOutput(null, signalHandler)
        }
    }
}
