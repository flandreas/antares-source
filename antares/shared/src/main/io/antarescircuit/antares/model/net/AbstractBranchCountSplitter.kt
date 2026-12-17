package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthImpl
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter

/**
 * An [AbstractSplitter] with a [BranchCount] property.
 *
 * The [BitWidth] of the narrow side depends on the value of [branchCount]. For example,
 * an [AbstractSplitter] with a wide side [BitWidth] of 8 and a [branchCount] of 2 has
 * 2 narrow side [DigitalPort]s each with 4 bits.
 */
abstract class AbstractBranchCountSplitter(
	bitWidth: BitWidth,
	branchCount: BranchCount,
	calculator: VerticeCalculator<AbstractSplitter>
) : AbstractSplitter(calculator) {

	var branchCount: BranchCount = branchCount
		set(value) {
			if (field != value) {
				// calling setSplitting() would cause infinite recursion
				if (BranchCount.isSplittingSupported(bitWidth, value)) {
					field = value
					updatePorts()
				}
			}
		}

	val supportedBranchCounts: List<BranchCount> get() = BranchCount.forBitWidth(bitWidth)

	override var bitWidth: BitWidth = bitWidth
		set(value) {
			if (field != value) {
				field = value
				branchCount =  BranchCount.forBitWidth(value).first()
				updatePorts()
				stateChanged()
			}
		}

	private var cachedNarrowSideBitWidth: BitWidth = BitWidth.of(bitWidth.width / branchCount.count)
	private var cachedNarrowSideWidth: Int = bitWidth.width / branchCount.count
	private var cachedBitWidthWidth: Int = if (bitWidth is BitWidthImpl) bitWidth.width else bitWidth.width
	private lateinit var cachedWideSidePort: DigitalPort
	internal var cachedWideSidePortImpl: DigitalPortImpl? = null
		private set
	private var cachedNarrowSidePorts: List<DigitalPort> = emptyList()
	private var cachedNarrowSidePortImpls: Array<DigitalPortImpl>? = null

	init {
		if (BranchCount.isSplittingSupported(bitWidth, branchCount)) {
			setSplitting(bitWidth, branchCount)
		} else {
			throw IllegalArgumentException("Splitting with bitWidth $bitWidth and branchCount $branchCount not supported")
		}
	}

	/** ---- [AbstractSplitter] */

	override val narrowSideBitWidth: BitWidth get() = cachedNarrowSideBitWidth

	override val wideSidePort: DigitalPort get() = cachedWideSidePort

	override val narrowSidePorts: List<DigitalPort> get() = cachedNarrowSidePorts

	override fun split(signal: DigitalSignal, signalHandler: SignalHandler) {
		val narrow = cachedNarrowSideBitWidth
		val narrowImpls = cachedNarrowSidePortImpls
		if (narrowImpls != null && signal is DefinedWord) {
			for (i in 0 until narrowImpls.size) {
				narrowImpls[i].setOutgoingSignalBuffered(signal.getSubword(narrow, i), signalHandler)
			}
			return
		}
		val narrowPorts = cachedNarrowSidePorts
		for (i in 0 until narrowPorts.size) {
			narrowPorts[i].setOutgoingSignalBuffered(signal.getSubword(narrow, i), signalHandler)
		}
	}

	override fun concentrate(signalHandler: SignalHandler) {
		val narrowImpls = cachedNarrowSidePortImpls
		val wideImpl = cachedWideSidePortImpl
		val narrowWidth = cachedNarrowSideWidth
		if (narrowImpls != null && wideImpl != null && cachedBitWidthWidth <= 32) {
			val count = narrowImpls.size
			var acc = 0
			var allDefined = true
			for (i in 0 until count) {
				val sig = narrowImpls[i].fastIncomingSignal
				if (sig is DefinedWord) {
					acc = acc or (sig.intValue shl (i * narrowWidth))
				} else {
					allDefined = false
					break
				}
			}
			if (allDefined) {
				wideImpl.setOutgoingSignalBuffered(DefinedWord.ofInt(bitWidth, acc), signalHandler)
				return
			}
		}
		val narrowPorts = cachedNarrowSidePorts
		val count = narrowPorts.size
		var acc = 0UL
		var allDefined = true
		for (i in 0 until count) {
			val signal = narrowPorts[i].getIncomingSignal()!!
			val v = if (signal is DefinedWord) signal.longValue else signal.toLong()
			if (v == null) {
				allDefined = false
				break
			}
			acc = acc or (v shl (i * narrowWidth))
		}
		val output = if (allDefined) {
			DefinedWord.of(bitWidth, acc)
		} else {
			val words = ArrayList<DigitalSignal>(count)
			for (i in 0 until count) {
				words.add(narrowPorts[i].getIncomingSignal()!!)
			}
			DigitalSignalFactory.of(words)
		}
		if (wideImpl != null) {
			wideImpl.setOutgoingSignalBuffered(output, signalHandler)
		} else {
			cachedWideSidePort.setOutgoingSignalBuffered(output, signalHandler)
		}
	}

	/** ---- [Storable] */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writeInt("branchCount", branchCount.count)
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		setSplitting(BitWidth.read("bitWidth", reader), BranchCount.withCount(reader.readInt("branchCount")))
	}

	/** ---- [AbstractBranchCountSplitter] */

	protected abstract fun createWideSidePort(): DigitalPort

	protected abstract fun createNarrowSidePort(index: Int): DigitalPort

	private fun setSplitting(bitWidth: BitWidth, branchCount: BranchCount) {
		if (!BranchCount.isSplittingSupported(bitWidth, branchCount)) {
			return
		}

		this.bitWidth = bitWidth
		this.branchCount = branchCount

		updatePorts()
	}

	protected open fun updatePorts() {
		cachedBitWidthWidth = if (bitWidth is BitWidthImpl) bitWidth.width else bitWidth.width
		cachedNarrowSideWidth = cachedBitWidthWidth / branchCount.count
		cachedNarrowSideBitWidth = BitWidth.of(cachedNarrowSideWidth)
		clearPorts()
		val wide = createWideSidePort()
		addPort(wide)
		cachedWideSidePort = wide
		cachedWideSidePortImpl = wide as? DigitalPortImpl

		val narrowList = ArrayList<DigitalPort>(branchCount.count)
		val narrowImplList = ArrayList<DigitalPortImpl>(branchCount.count)
		var allImpl = true
		for (index in 0 until cachedBitWidthWidth step cachedNarrowSideWidth) {
			val narrowPort = createNarrowSidePort(index)
			addPort(narrowPort)
			narrowList.add(narrowPort)
			if (narrowPort is DigitalPortImpl) {
				narrowImplList.add(narrowPort)
			} else {
				allImpl = false
			}
		}
		cachedNarrowSidePorts = narrowList
		cachedNarrowSidePortImpls = if (allImpl) narrowImplList.toTypedArray() else null
	}
}