package io.antarescircuit.antares.model.input

import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.speed.SystemSpeedCategory
import io.antarescircuit.jabbah.graph.model.vertice.AbstractInteractableVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

abstract class AbstractAntaresInteractableVertice<S: Any>(
    calculator: VerticeCalculator<*>,
) : AbstractInteractableVertice<S>(calculator) {

    companion object {
        val DEF_PROP_DELAY get() = CurrentSwitchPropagationDelay.value
    }

    override var interactivePropagationDelay: Long = DEF_PROP_DELAY.value

    /**
     * At the slow (animated) speed, each wave of signal changes takes a visible animation, so simulated time advances
     * only a few nanoseconds per second in larger circuits, and the interactive delay would leave a click pending for
     * minutes. There the change is requested for the next nanosecond, so it applies with the next wave.
     */
    override fun requestSetSignal(signal: S, signalHandler: SignalHandler) {
        if (signalHandler.systemSpeedCategory.systemSpeedCategory == SystemSpeedCategory.Explore) {
            requestSetSignalAfter(signal, signalHandler, minOf(effectivePropagationDelay, 1L))
        } else {
            super.requestSetSignal(signal, signalHandler)
        }
    }

    /** ---- [Storable] interface */

    override fun read(reader: StoreReader) {
        super.read(reader)
        if (reader.hasAttribute("interactivePropagationDelay")) {
            interactivePropagationDelay = reader.readLong("interactivePropagationDelay")
        }
    }

    override fun write(writer: StoreWriter) {
        super.write(writer)
        if (interactivePropagationDelay != DEF_PROP_DELAY.value) {
            writer.writeLong("interactivePropagationDelay", interactivePropagationDelay)
        }
    }
}