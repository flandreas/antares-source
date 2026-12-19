package io.antarescircuit.antares.model.plexer

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.PortType.OUTPUT

class Multiplexer : AbstractPlexer(BASE_KEY, OUTPUT, INPUT_PORTS_CHANGED) {

    companion object {
        const val BASE_KEY = "antares.multiplexer"
        const val INPUT_PORTS_CHANGED = "inputPortsChanged"
        const val SELECTOR_BASE_KEY = "$BASE_KEY.selector"
        const val USE_ENABLE_PORT_BASE_KEY = "$BASE_KEY.useEnablePort"
        const val ENABLE_LOGIC_BASE_KEY = "$BASE_KEY.enableLogic"
    }

    val output: DigitalPort get() = commonPort
    val dataInputPorts: List<DigitalPort> get() = branchPorts
    val selectedInput: DigitalPort? get() = selectedPort

    override fun writeOutputs(signal: DigitalSignal, signalHandler: SignalHandler) {
        output.setOutgoingSignalBuffered(signal, signalHandler)
    }
}
