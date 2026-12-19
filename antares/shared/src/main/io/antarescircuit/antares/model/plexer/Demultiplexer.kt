package io.antarescircuit.antares.model.plexer

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.PortType.INPUT

class Demultiplexer : AbstractPlexer(BASE_KEY, INPUT, OUTPUT_PORTS_CHANGED) {

    companion object {
        const val BASE_KEY = "antares.demultiplexer"
        const val OUTPUT_PORTS_CHANGED = "outputPortsChanged"
        const val SELECTOR_BASE_KEY = "$BASE_KEY.selector"
        const val USE_ENABLE_PORT_BASE_KEY = "$BASE_KEY.useEnablePort"
        const val ENABLE_LOGIC_BASE_KEY = "$BASE_KEY.enableLogic"
    }

    val input: DigitalPort get() = commonPort
    val dataOutputPorts: List<DigitalPort> get() = branchPorts
    val selectedOutput: DigitalPort? get() = selectedPort

    override fun writeOutputs(signal: DigitalSignal, signalHandler: SignalHandler) {
        val selected = selectedOutput
        val zero = DigitalSignalFactory.falseValue(bitWidth)
        for (port in dataOutputPorts) {
            // With no route, the control state (Z or error) applies to every output.
            port.setOutgoingSignalBuffered(if (selected == null || port === selected) signal else zero, signalHandler)
        }
    }
}
