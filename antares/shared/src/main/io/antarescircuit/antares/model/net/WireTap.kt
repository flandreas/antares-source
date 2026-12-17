package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.*
import io.antarescircuit.antares.model.signal.Word
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.GraphActorData
import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.Vertice
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

class WireTap(
	bitWidth: BitWidth = BitWidth.BW_2,
	narrowBitWidth: BitWidth = BitWidth.BW_1,
	narrowPortCount: PortCount = PortCount.ONE,
) : AbstractSplitter(CALCULATOR) {

	companion object {

		private const val BASE_RESOURCE_KEY = "library.element.WireTap"
		private val TYPE get() = Translations.getString("${BASE_RESOURCE_KEY}.name")
		private val TYPE_DESC get() = Translations.getOptionalString("${BASE_RESOURCE_KEY}.desc")

		private val CALCULATOR = Calculator()

		private class Calculator : VerticeCalculator<AbstractSplitter> {
			override fun calculate(vertice: AbstractSplitter, data: GraphActorData, signalHandler: SignalHandler) {
				val changedPortId = data.changedPort!!.portId
				if (changedPortId == 1) {
					vertice.split(data.getSignal(1)!!, signalHandler)
				} else {
					vertice.concentrate(signalHandler)
				}
			}
		}
	}

	override val type: String get() = TYPE
	override val typeDesc: String? get() = TYPE_DESC

	private var config: WireTapConfig = WireTapConfig(bitWidth, narrowBitWidth, narrowPortCount)

	override var bitWidth: BitWidth
		get() = config.wideSideBitWidth
		set(value) {
			if (config.wideSideBitWidth != value) {
				config = config.withWideSideBitWidth(value)
				updatePorts()
				stateChanged()
			}
		}
	override var narrowSideBitWidth: BitWidth
		get() = config.narrowSideBitWidth
		set(value) {
			if (config.narrowSideBitWidth != value) {
				config = config.withNarrowSideBitWidth(value)
				updatePorts()
				stateChanged()
			}
		}

	val tapCount: PortCount get() = config.narrowPortCount

	private lateinit var cachedWideSidePort: DigitalPort
	private var cachedNarrowSidePorts: List<DigitalPort> = emptyList()

	init {
		propagationDelay = LongValueImpl.ZERO
		createPorts()
	}

	private fun createPorts() {
		clearPorts()

		val wide = DigitalPortImpl(PortType.INOUT, bitWidth = bitWidth)
		addPort(wide)
		cachedWideSidePort = wide
		val narrowList = ArrayList<DigitalPort>(config.narrowPortCount.count)
		for (i in 0 until config.narrowPortCount.count) {
			val port = DigitalPortImpl(PortType.INOUT, bitWidth = narrowSideBitWidth)
			addPort(port)
			narrowList.add(port)
		}
		cachedNarrowSidePorts = narrowList
		updatePorts()
	}

	/** ---- [AbstractSplitter] */

	override val wideSidePort: DigitalPort get() = cachedWideSidePort

	override val narrowSidePorts: List<DigitalPort> get() = cachedNarrowSidePorts

	/** ---- [Vertice] */

	override val requireUniquePortNames: Boolean get() = false

	override fun split(signal: DigitalSignal, signalHandler: SignalHandler) {
		val narrowWidth = narrowSideBitWidth
		val narrowPorts = cachedNarrowSidePorts
		val positions = config.tapPositions
		val longVal = if (signal is DefinedWord) signal.longValue else signal.toLong()
		if (longVal != null) {
			for (i in 0 until narrowPorts.size) {
				val pos = positions[i]
				val sub = if (pos >= 64) 0UL else (longVal shr pos)
				narrowPorts[i].setOutgoingSignalBuffered(DefinedWord.of(narrowWidth, sub), signalHandler)
			}
			return
		}
		val nw = narrowWidth.width
		for (i in 0 until narrowPorts.size) {
			val pos = positions[i]
			val outputBits = ArrayList<Bit>(nw)
			for (bitIndex in 0 until nw) {
				outputBits.add(signal.bitAt(pos + bitIndex))
			}
			narrowPorts[i].setOutgoingSignalBuffered(DigitalSignalFactory.ofBits(outputBits), signalHandler)
		}
	}

	override fun concentrate(signalHandler: SignalHandler) {
		val narrowPorts = cachedNarrowSidePorts
		val nw = narrowSideBitWidth.width
		val positions = config.tapPositions
		val bits = ArrayList<Bit>(bitWidth.width)
		for (i in 0 until bitWidth.width) {
			bits.add(Bit.Undefined)
		}
		for (i in 0 until narrowPorts.size) {
			val signal = narrowPorts[i].getIncomingSignal()!!
			val pos = positions[i]
			for (bitIndex in 0 until nw) {
				bits[pos + bitIndex] = signal.bitAt(bitIndex)
			}
		}
		cachedWideSidePort.setOutgoingSignalBuffered(DigitalSignalFactory.ofBits(bits), signalHandler)
	}

	/** ---- [Storable] */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writeStorable("config", config)
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		config = reader.readStorable("config")
		createPorts()
		updateNarrowPorts()
	}

	override fun removePort(port: Port<*>) {
		if (port.portId != portsCount) {
			throw IllegalArgumentException("Can only remove last Port from WireTap")
		}
		super.removePort(port)
		config = config.withRemovedNarrowPort()
		rebuildNarrowPortCache()
	}

	/** ---- [WireTap] */

	fun getTapPosition(index: Int): Int = config.tapPositions[index]

	fun setTapPosition(index: Int, pos: Int) {
		config = config.withTapPosition(index, pos)
		updateNarrowPort(getPort<Any>(index + 2) as DigitalPort, index)
	}

	/** ---- Dynamic Port management */

	fun addNarrowPorts(count: Int): List<DigitalPort> {
		val ports = mutableListOf<DigitalPort>()
		config = config.withAddedNarrowPorts(count)
		for (i in 0 until count) {
			DigitalPortImpl(PortType.INOUT, bitWidth = narrowSideBitWidth).also {
				addPort(it)
				ports.add(it)
			}
		}
		rebuildNarrowPortCache()
		updatePorts()
		return ports
	}

	private fun rebuildNarrowPortCache() {
		val all = getPorts()
		val narrowList = ArrayList<DigitalPort>((all.size - 1).coerceAtLeast(0))
		for (i in 1 until all.size) {
			narrowList.add(all[i] as DigitalPort)
		}
		cachedNarrowSidePorts = narrowList
	}

	private fun updatePorts() {
		updateWidePort()
		updateNarrowPorts()
	}

	private fun updateWidePort() {
		(getPort<DigitalSignal>(1) as DigitalPort).bitWidth = bitWidth
	}

	private fun updateNarrowPorts() {
		for (i in 0 until tapCount.count) {
			updateNarrowPort((getPort<DigitalSignal>(i + 2) as DigitalPort), i)
		}
	}

	private fun updateNarrowPort(port: DigitalPort, index: Int) {
		port.apply {
			bitWidth = narrowSideBitWidth
			name = createNarrowPortName(index)
		}
	}

	private fun createNarrowPortName(i: Int): String {
		val pos = config.tapPositions[i]
		return if (narrowSideBitWidth == BitWidth.BW_1) {
			"$pos"
		} else {
			"$pos..${pos + narrowSideBitWidth.width - 1}"
		}
	}
}