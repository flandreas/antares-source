package io.antarescircuit.antares.model.input

import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

abstract class AbstractSwitch<T : AbstractSwitch<T>>(
	calculator: VerticeCalculator<T>
) : AbstractAntaresInteractableVertice<Boolean>(calculator) {

	companion object {
		open class AbstractSwitchCalculator<T : AbstractSwitch<T>> : VerticeCalculator<T> {
			override fun calculate(vertice: T, data: GraphActorData, signalHandler: SignalHandler) {
				vertice.calculate(signalHandler)
			}
		}
	}

	val isOn: Boolean get() = signal ?: false

	var closedOnStart: Boolean = false

	/** ---- [Actor] interface */

	override fun executionInitialize(signalHandler: SignalHandler) {
		super.executionInitialize(signalHandler)
		setSignal(closedOnStart, signalHandler)
	}

	override fun executionStart(signalHandler: SignalHandler) {
		super.executionStart(signalHandler)
		requestSetSignal(closedOnStart, signalHandler)
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		super.executionStopped(signalHandler)
		setSignal(false, signalHandler)
		setInteractionEnabled(true, signalHandler)
	}

	/** ---- [AbstractSwitch] */

	/** Switches on or off; while a change is still being processed, the opposite of its result is queued. */
	open fun toggle(signalHandler: SignalHandler) {
		val pending = pendingSignal
		if (pending != null) {
			bufferSignal(!pending, signalHandler)
		} else if (isOn) {
			off(signalHandler)
		} else {
			on(signalHandler)
		}
	}

	open fun on(signalHandler: SignalHandler) {
		if (enabled && !isOn) {
			requestSetSignal(true, signalHandler)
		}
	}

	open fun off(signalHandler: SignalHandler) {
		if (enabled && isOn) {
			requestSetSignal(false, signalHandler)
		}
	}

	protected fun delayedOff(signalHandler: SignalHandler, delayedBy: Long) {
		if (enabled && isOn) {
			requestSetSignalAfter(false, signalHandler, delayedBy)
		}
	}

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		if (closedOnStart) {
			writer.writeBoolean("closedOnStart", closedOnStart)
		}
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		if (reader.hasAttribute("closedOnStart")) {
			closedOnStart = reader.readBoolean("closedOnStart")
		}
	}
}