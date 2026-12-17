package io.antarescircuit.antares.model.gate

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.antares.model.signal.BitWidthImpl
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.truthtable.TruthTableModel
import io.antarescircuit.antares.model.vertice.AdjustableBitWidth
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.graph.model.*
import io.antarescircuit.jabbah.graph.model.vertice.CalculatingVertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

/**
 * A digital gate is a [Vertice] that performs a basic logical operation on [DigitalSignal]s, whose number
 * of [InputPort]s can be chosen by the user up to a certain limit.
 */
abstract class AbstractLogicGate(
	gateType: LogicGateType,
	inputCount: PortCount,
	bitWidth: BitWidth = BitWidth.BW_1,
	val minInputCount: PortCount = DEF_MIN_INPUT_COUNT,
	val maxInputCount: PortCount = DEF_MAX_INPUT_COUNT
) : CalculatingVertice(gateType.calculator), MultiSignalSource<DigitalSignal>, AdjustableBitWidth {

    companion object {
        val LOG by logger(AbstractLogicGate::class)

		val DEFAULT_PROPAGATION_DELAY get() = CurrentDefaultPropagationDelay.value

        val DEF_MIN_INPUT_COUNT = PortCount.TWO
        val DEF_MAX_INPUT_COUNT = PortCount.SIXTEEN
    }

	/** Cached concrete calculator reference avoiding [LogicGateType] interface dispatch per step. */
	private var cachedCalculator: AbstractLogicGateCalculator = gateType.calculator

	/** Cached concrete ports populated in [executionInitialize] for zero-interface-dispatch gate evaluation. */
	private var fastInputs: Array<DigitalPortImpl>? = null
	private var fastOutput: DigitalPortImpl? = null
	private var cachedBitWidthWidth: Int = if (bitWidth is BitWidthImpl) bitWidth.width else bitWidth.width

	var gateType: LogicGateType = gateType
		set(value) {
			if (field != value) {
				field = value
				cachedCalculator = value.calculator
				(getOutput<DigitalSignal>() as DigitalPort).logic = gateType.outputLogic
				stateChanged()
			}
		}

	val chosenInputCount: PortCount get() = PortCount.of(inputCount)

	var bitWidth: BitWidth = bitWidth
		set(value) {
			if (field != value) {
				field = value
				cachedBitWidthWidth = if (value is BitWidthImpl) value.width else value.width
				getInputs().map { it as DigitalPort }.forEach { it.bitWidth = value }
				(getOutput<DigitalSignal>() as DigitalPort).bitWidth = value
				stateChanged()
			}
		}

    init {
	    require(inputCount.count >= minInputCount.count) { "InputCount ${inputCount.count} below min ${minInputCount.count}" }
	    require(inputCount.count <= maxInputCount.count) { "InputCount ${inputCount.count} above max ${maxInputCount.count}" }

		propagationDelay = DEFAULT_PROPAGATION_DELAY
	    setupInputCount(inputCount)
    }

	private fun setupInputCount(inputCount: PortCount) {
		clearPorts()
		for (i in 1..inputCount.count) {
			addPort(createInputPort())
		}
		addPort(createOutputPort())
	}

	/** ---- [CalculatingVertice] */

	override val calculator: VerticeCalculator<*> get() = cachedCalculator

	override fun actImpl(signalHandler: SignalHandler, data: ActorData) {
		val calc = cachedCalculator
		val out = fastOutput
		val inputs = fastInputs
		if (out != null && inputs != null && bitWidth is BitWidthImpl && cachedBitWidthWidth <= 32) {
			val fastResult = calc.calculateGateFast(inputs, bitWidth)
			if (fastResult != null) {
				out.setOutgoingSignalBuffered(fastResult, signalHandler)
				if (out !== extractChangedPort(data)) {
					out.flush(signalHandler, extractForce(data))
				}
				stateChanged(signalHandler)
				return
			}
		}
		calc.calculate(this, data as GraphActorData, signalHandler)
		if (out != null) {
			if (out !== extractChangedPort(data)) {
				out.flush(signalHandler, extractForce(data))
			}
		} else {
			flush(signalHandler, data)
		}
		stateChanged(signalHandler)
	}

	override fun <T : Any> addPort(port: Port<T>) {
		super.addPort(port)
		fastInputs = null
		fastOutput = null
	}

	override fun removePort(port: Port<*>) {
		super.removePort(port)
		fastInputs = null
		fastOutput = null
	}

	/** ---- [GraphElement] */

	override fun graphParamsChanged(graph: Graph) {
		super.graphParamsChanged(graph)
		(bitWidth as? BitWidthExpression)?.let { it.evaluateIn(graph)?.let { bw -> bitWidth = bw } }
	}

    /** ---- [Storable] interface */

    override fun write(writer: StoreWriter) {
        super.write(writer)
	    if (chosenInputCount.count > 1) {
		    writer.writeInt("inputCount", chosenInputCount.count)
	    }
        if (StringUtils.isNotEmpty(getOutput<DigitalSignal>().name)) {
            writer.writeString("outputName", getOutput<DigitalSignal>().name!!)
        }
	    writer.writeIntegers("negatedInputs", negatedInputPortIds)
	    if (bitWidth is BitWidthExpression || bitWidth.width != BitWidth.BW_1.width) {
		    bitWidth.write("bitWidth", writer)
	    }
	    for (i in 1..chosenInputCount.count) {
			if (StringUtils.isNotEmpty(getInput<DigitalSignal>(i).name)) {
				writer.writeString("inputName$i", getInput<DigitalSignal>(i).name!!)
			}
	    }
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
	    if (reader.hasAttribute("inputCount")) {
			// Backward compatibility: NotGate was stored without inputCount
		    setupInputCount(PortCount.of(reader.readInt("inputCount")))
	    }
        if (reader.hasAttribute("outputName")) {
            getOutput<DigitalSignal>().name = reader.readString("outputName")
        }
	    if (reader.hasAttribute("negatedInputs")) {
	    	reader.readIntegers("negatedInputs").forEach {
			    (getInput<DigitalSignal>(it) as DigitalPort).logic = Logic.NEGATIVE
		    }
	    }
	    if (reader.hasAttribute("bitWidth")) {
		    bitWidth = BitWidth.read("bitWidth", reader)
	    }
	    for (i in 1.. chosenInputCount.count) {
			val propName = "inputName$i"
		    if (reader.hasAttribute(propName)) {
			    getInput<DigitalSignal>(i).name = reader.readString(propName)
		    }
	    }
    }

	/** ---- [MultiSignalSource] */

	override val signalCount: Int get() = inputCount

	internal val outputPort: OutputPort<DigitalSignal> get() = fastOutput ?: getOutput()

	override fun getSignal(id: Int): DigitalSignal {
		val inputPort = getInput<DigitalSignal>(id) as DigitalPort
		val sig = inputPort.getIncomingSignal()!!
		return if (inputPort.logic == Logic.POSITIVE) sig else sig.not()
	}

	/** ---- [AdjustableBitWidth] */

	override fun adjustBitWidth(portId: Int, bitWidth: BitWidth): Boolean {
		if (!isConnected) {
			this.bitWidth = bitWidth
			return true
		} else {
			// If already connected, other ports might require another BitWidth
			return false
		}
	}

    /** ---- [Actor] interface */

	override fun executionInitialize(signalHandler: SignalHandler) {
		super.executionInitialize(signalHandler)
		cachedBitWidthWidth = if (bitWidth is BitWidthImpl) bitWidth.width else bitWidth.width
		val allPorts = getPorts()
		val inList = ArrayList<DigitalPortImpl>(allPorts.size)
		var outPort: DigitalPortImpl? = null
		var outCount = 0
		var allConcrete = true
		for (i in 0 until allPorts.size) {
			val p = allPorts[i]
			if (p is DigitalPortImpl) {
				if (p.portType.isInput) {
					if (p.portId != inList.size + 1) {
						allConcrete = false
						break
					}
					inList.add(p)
				} else if (p.portType.isOutput) {
					outPort = p
					outCount++
				}
			} else {
				allConcrete = false
			}
		}
		if (allConcrete && outCount == 1 && outPort != null && inList.isNotEmpty()) {
			fastInputs = inList.toTypedArray()
			fastOutput = outPort
		} else {
			fastInputs = null
			fastOutput = null
		}
	}

	override fun executionStopped(signalHandler: SignalHandler) {
		super.executionStopped(signalHandler)
		fastInputs = null
		fastOutput = null
	}

    override fun executionStart(signalHandler: SignalHandler) {
        super.executionStart(signalHandler)
        requestActingAfter(signalHandler, propagationDelay.value / 2, createActorData(null))
    }

    /** ---- [AbstractLogicGate] */

	open fun createInputPort(): InputPort<DigitalSignal> = DigitalPortImpl.createInput(logic = Logic.POSITIVE, name = null, bitWidth = bitWidth)

	/** ---- [AbstractLogicGate] */

    /**
     * Called by setter [chosenInputCount] which establishes the required [InputPort] and a single [OutputPort],
     * which is created by this method.
     */
    protected open fun createOutputPort(): OutputPort<DigitalSignal> =
		DigitalPortImpl.createOutput(logic = gateType.outputLogic, name = null, bitWidth = bitWidth)

	fun getNegateInput(portId: Int): Boolean = (getInput<DigitalSignal>(portId) as DigitalPort).logic == Logic.NEGATIVE

	fun setNegateInput(portId: Int, value: Boolean) {
		if (value != getNegateInput(portId)) {
			(getInput<DigitalSignal>(portId) as DigitalPort).logic = Logic.negated(value)
		}
	}

	fun calculateTruthTable(): TruthTableModel {
		val inputColumns = mutableListOf<TruthTableModel.Column>()
		for (portId in 1..chosenInputCount.count) {
			val port = getInput<DigitalSignal>(portId) as DigitalPort
			inputColumns.add(TruthTableModel.Column("I$portId", port.logic))
		}
		return TruthTableModel(inputColumns, listOf("O")).calculate {
			(calculator as AbstractLogicGateCalculator).calculateMultiBit(it)
		}
	}


	private val negatedInputPortIds: List<Int> get() =
		getInputs()
			.map { it as DigitalPort }
			.filter { it.logic == Logic.NEGATIVE }
			.map { it.portId }
}