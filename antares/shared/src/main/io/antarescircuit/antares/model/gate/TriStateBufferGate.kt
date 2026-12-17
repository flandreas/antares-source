package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.*
import io.antarescircuit.antares.model.signal.Bit.Error
import io.antarescircuit.antares.model.signal.Bit.Undefined
import io.antarescircuit.antares.model.vertice.AdjustableBitWidth
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.GraphElement
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class TriStateBufferCalculator : VerticeCalculator<TriStateBufferGate> {

	override fun calculate(vertice: TriStateBufferGate, data: GraphActorData, signalHandler: SignalHandler) {
		val control = effectiveGateInputBit(data.getSignal<DigitalSignal>(2)!!.bitAt(0))
		val result = when (control) {
			Error -> DigitalSignalFactory.error(vertice.bitWidth)
			else -> {
				if (vertice.enableLogic.evaluate(control.isSet)) {
					calculateOutputValue(vertice, data.getSignal(1)!!)
				} else {
					DigitalSignalFactory.undefined(vertice.bitWidth)
				}
			}
		}
		vertice.getOutputPort().setOutgoingSignalBuffered(result, signalHandler)
	}

	private fun calculateOutputValue(vertice: TriStateBufferGate, inputValue: DigitalSignal): DigitalSignal {
		if (inputValue is Word && !inputValue.isPartiallyUndefined) {
			return inputValue
		}
		if (inputValue is DefinedWord) {
			return Word.of(inputValue.bitWidth, inputValue.longValue)
		}
		return DigitalSignalFactory.ofBits(inputValue.bits.map {
			when (it) {
				Undefined -> vertice.undefinedInputResult
				else -> it
			}
		})
	}
}

open class TriStateBufferGate(
    bitWidth: BitWidth = BitWidth.BW_1,
    enableLogic: Logic = Logic.POSITIVE
) : CalculatingVertice(CALCULATOR), AdjustableBitWidth {

    companion object {
	    private const val BASE_RESOURCE_KEY = "library.element.TriStateBuffer"
	    private val TYPE get() = Translations.getString("$BASE_RESOURCE_KEY.name")
	    private val TYPE_DESC get() = Translations.getOptionalString("$BASE_RESOURCE_KEY.desc")

	    const val ENABLE_PORT_NAME = "EN"
        val CALCULATOR = TriStateBufferCalculator()
    }

	val isOn: Boolean get() {
		val controlBit = getEnablePort().getIncomingSignal()?.bitAt(0)
		return controlBit?.let { enableLogic.evaluate(it.isSet) } ?: false
	}

	private val inputPortImpl: DigitalPortImpl
	private val enablePortImpl: DigitalPortImpl
	private val outputPortImpl: DigitalPortImpl

    init {
        propagationDelay = AbstractLogicGate.DEFAULT_PROPAGATION_DELAY

		inputPortImpl = DigitalPortImpl.createInput(Logic.POSITIVE, null, bitWidth) as DigitalPortImpl
		enablePortImpl = DigitalPortImpl.createInput(enableLogic, ENABLE_PORT_NAME, BitWidth.BW_1) as DigitalPortImpl
		outputPortImpl = DigitalPortImpl.createTriStateOutput(Logic.POSITIVE, null, bitWidth) as DigitalPortImpl

        addPort(inputPortImpl)
        addPort(enablePortImpl)
	    addPort(outputPortImpl)
    }

	override fun actImpl(signalHandler: SignalHandler, data: ActorData) {
		if (!isActualPortValueData(data)) {
			super.actImpl(signalHandler, data)
			return
		}
		val enableSig = enablePortImpl.fastIncomingSignal
		val result = if (enableSig is DefinedWord) {
			val enabled = if (enableLogic == Logic.POSITIVE) (enableSig.intValue and 1) != 0 else (enableSig.intValue and 1) == 0
			if (enabled) {
				val inputVal = inputPortImpl.fastIncomingSignal
				if (inputVal is Word && !inputVal.isPartiallyUndefined) {
					inputVal
				} else if (inputVal is DefinedWord) {
					Word.of(inputVal.bitWidth, inputVal.longValue)
				} else {
					DigitalSignalFactory.ofBits(inputVal.bits.map { if (it == Undefined) undefinedInputResult else it })
				}
			} else {
				DigitalSignalFactory.undefined(bitWidth)
			}
		} else {
			val control = effectiveGateInputBit(enableSig.bitAt(0))
			when (control) {
				Error -> DigitalSignalFactory.error(bitWidth)
				else -> if (enableLogic.evaluate(control.isSet)) {
					val inputVal = inputPortImpl.fastIncomingSignal
					if (inputVal is Word && !inputVal.isPartiallyUndefined) {
						inputVal
					} else if (inputVal is DefinedWord) {
						Word.of(inputVal.bitWidth, inputVal.longValue)
					} else {
						DigitalSignalFactory.ofBits(inputVal.bits.map { if (it == Undefined) undefinedInputResult else it })
					}
				} else {
					DigitalSignalFactory.undefined(bitWidth)
				}
			}
		}
		outputPortImpl.setOutgoingSignalBuffered(result, signalHandler)
		if (outputPortImpl !== extractChangedPort(data)) {
			outputPortImpl.flush(signalHandler, extractForce(data))
		}
		stateChanged(signalHandler)
	}

	override val type: String get() = TYPE
	override val typeDesc: String? get() = TYPE_DESC

	var bitWidth: BitWidth = bitWidth
        set(value) {
            if (field != value) {
                field = value
                getInputPort().bitWidth = value
                getOutputPort().bitWidth = value
                stateChanged()
            }
        }

    var enableLogic: Logic = enableLogic
        set(value) {
            if (field != value) {
                field = value
                getEnablePort().logic = value
                stateChanged()
            }
        }

	@Suppress("unused") // Reflection
	val isNegative: Boolean get() = enableLogic == Logic.NEGATIVE

	/** ---- [GraphElement] */

	override fun graphParamsChanged(graph: Graph) {
		super.graphParamsChanged(graph)
		(bitWidth as? BitWidthExpression)?.let { it.evaluateIn(graph)?.let { bw -> bitWidth = bw } }
	}

    /** ---- [Storable] interface */

    override fun write(writer: StoreWriter) {
        super.write(writer)
	    bitWidth.write("bitWidth", writer)
        writer.writeString("logic", enableLogic.customName)
	    if (StringUtils.isNotEmpty(getInput<DigitalSignal>().name)) {
		    writer.writeString("inputName", getInput<DigitalSignal>().name!!)
	    }
	    if (StringUtils.isNotEmpty(getOutput<DigitalSignal>().name)) {
		    writer.writeString("outputName", getOutput<DigitalSignal>().name!!)
	    }
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
	    bitWidth = BitWidth.read("bitWidth", reader)
        enableLogic = Logic.withName(reader.readString("logic"))
	    if (reader.hasAttribute("inputName")) {
		    getInput<DigitalSignal>().name = reader.readString("inputName")
	    }
	    if (reader.hasAttribute("outputName")) {
		    getOutput<DigitalSignal>().name = reader.readString("outputName")
	    }
    }

    /** ---- [Actor] */

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

	/** --- [AdjustableBitWidth] */

	override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
		if (portId == 2) {
			return false
		}
		this.bitWidth = bitWidth
		return true
	}

    /** ---- [TriStateBufferGate] */

    /** The result [Bit] if the input is [Bit.Undefined]. */
    open val undefinedInputResult: Bit get() = Bit.False

    fun getInputPort(): DigitalPort = getPortAtIndex<DigitalSignal>(0) as DigitalPort

    fun getEnablePort(): DigitalPort = getPortAtIndex<DigitalSignal>(1) as DigitalPort

    fun getOutputPort(): DigitalPort = getPortAtIndex<DigitalSignal>(2) as DigitalPort
}
