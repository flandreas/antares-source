package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator


/**
 * A [VerticeCalculator] for [RAM].
 */
class RAMCalculator : VerticeCalculator<RAM> {

    companion object {
        val LOG by logger(RAMCalculator::class)
    }

    override fun calculate(vertice: RAM, data: GraphActorData, signalHandler: SignalHandler) {
        if (vertice.hasClock) {
            calculateClocked(vertice, data, signalHandler)
        } else {
            calculateUnclocked(vertice, data, signalHandler)
        }
    }

    private fun calculateClocked(ram: RAM, data: GraphActorData, signalHandler: SignalHandler) {
        if (data.changedPort === ram.getClearInput()) {
            ram.clear()
        }

        // The output follows the current inputs, not only the port that changed, since several inputs can change at once
        if (!ram.isSelected) {
            undefinedOutput(ram, signalHandler)
            return
        }

        val addressInt: Int? = ram.getAddressInput().getIncomingSignal()?.toMemoryAddress()
        if (addressInt == null) {
            undefinedOutput(ram, signalHandler)
            return
        }
        ram.currentSelectedAddress = addressInt

        if (!signalHandler.isInitializationEvent && data.changedPort === ram.getClockInput()!!) {
            if (ram.getClockInput()!!.getIncomingSignal() == DigitalSignalFactory.of(true) && ram.isWrite) {
                write(ram, signalHandler)
            }
        }

        if (ram.isRead) {
            read(ram, signalHandler)
        } else if (!ram.separateDataPorts || data.changedPort === ram.getWriteInput()) {
            // A shared D is released while writing; separate ports keep showing the written data
            undefinedOutput(ram, signalHandler)
        }
    }

    private fun calculateUnclocked(ram: RAM, data: GraphActorData, signalHandler: SignalHandler) {
        if (data.changedPort === ram.getClearInput()) {
            ram.clear()
            read(ram, signalHandler)
        }

        if (ram.isChipSelected) {
            undefinedOutput(ram, signalHandler)
            return
        }

	    val addressInt: Int? = ram.getAddressInput().getIncomingSignal()?.toMemoryAddress()
	    if (addressInt == null) {
		    undefinedOutput(ram, signalHandler)
		    return
	    }
	    ram.currentSelectedAddress = addressInt

	    if (data.changedPort === ram.getAddressInput()) {
		    readOrWrite(ram, signalHandler)
	    } else if (data.changedPort === ram.getDataPort()) {
		    readOrWrite(ram, signalHandler)
	    } else if (data.changedPort === ram.getChipSelectInput()) {
		    readOrWrite(ram, signalHandler)
	    } else if (data.changedPort === ram.getWriteInput()) {
            if (ram.isRead) {
                read(ram, signalHandler)
            } else {
                // A shared D is released while writing; a rising write enable writes the data already present
                if (!ram.separateDataPorts) {
                    undefinedOutput(ram, signalHandler)
                }
                if (ram.isWrite) {
                    write(ram, signalHandler)
                }
            }
        } else if (ram.separateDataPorts && data.changedPort === ram.getDataInput()) {
            readOrWrite(ram, signalHandler)
        } else if (data.changedPort === null) {
	    	if (ram.isRead) {
	    		read(ram, signalHandler)
		    }
	    }
    }

    private fun readOrWrite(ram: RAM, signalHandler: SignalHandler) {
        if (ram.isWrite) {
            write(ram, signalHandler)
        } else {
            read(ram, signalHandler)
        }
    }

    private fun undefinedOutput(ram: RAM, signalHandler: SignalHandler) {
        ram.getDataPort().setOutgoingSignalBuffered(DigitalSignalFactory.undefined(ram.dataWidth), signalHandler)
    }

    private fun read(ram: RAM, signalHandler: SignalHandler) {
        val addressInt = ram.getAddressInput().getIncomingSignal()!!.toMemoryAddress()
	    val value = if (addressInt != null) {
			DigitalSignalFactory.of(ram.dataWidth, ram.read(addressInt))
		}  else {
			DigitalSignalFactory.undefined(ram.dataWidth)
	    }
	    ram.getDataPort().setOutgoingSignalBuffered(value, signalHandler)
    }

    private fun write(ram: RAM, signalHandler: SignalHandler) {
        val address = ram.getAddressInput().getIncomingSignal()
        val data = ram.getEffectiveDataInput().getIncomingSignal()

	    val addressInt = address!!.toMemoryAddress()
	    val dataValue = data!!.toLong()

	    if (addressInt != null && dataValue != null) {
            LOG.trace("Writing into RAM: address=$addressInt, value=$dataValue")
		    ram.write(addressInt, dataValue, signalHandler)
            if (ram.separateDataPorts) {
                ram.getDataPort().setOutgoingSignalBuffered(data, signalHandler)
            }
	    }
    }
}
