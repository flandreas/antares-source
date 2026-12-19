package io.antarescircuit.antares.model.input

import io.antarescircuit.antares.model.gate.CurrentDefaultPropagationDelay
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
     * Requests [signal] after the interactive delay, but not before the current state has been kept for
     * [minimumHold], so that a short press still gives a pulse that the parts behind don't filter.
     *
     * At the slow (animated) speed, each wave of signal changes takes a visible animation, so simulated time advances
     * only a few nanoseconds per second in larger circuits, and the interactive delay would leave a click pending for
     * minutes. There a change is requested for the next nanosecond, so it applies with the next wave.
     */
    override fun requestSetSignal(signal: S, signalHandler: SignalHandler) {
        val explore = signalHandler.systemSpeedCategory.systemSpeedCategory == SystemSpeedCategory.Explore
        val delay = if (explore) minOf(effectivePropagationDelay, 1L) else effectivePropagationDelay
        val held = signalChangeTime?.let { signalHandler.executionTime - it }
        val remaining = if (held == null) 0 else minimumHold(signal, explore) - held
        requestSetSignalAfter(signal, signalHandler, maxOf(delay, remaining))
    }

    /**
     * The time the current state is kept at least before it changes to [signal], measured from when it was applied.
     * At the slow speed, where changes skip the interactive delay, this is twice the default gate delay (at most the
     * interactive delay): long enough for a pulse to pass the gates behind, short enough to apply within about a wave.
     */
    protected open fun minimumHold(signal: S, explore: Boolean): Long =
        if (explore) minOf(effectivePropagationDelay, 2 * CurrentDefaultPropagationDelay.value.value) else 0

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
