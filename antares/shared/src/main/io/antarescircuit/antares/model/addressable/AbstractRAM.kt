package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.model.gate.AbstractLogicGate
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.IssueImpl
import io.antarescircuit.jabbah.base.IssueSeverity
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.graph.model.SignalUtil
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatile
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileStorable
import io.antarescircuit.jabbah.graph.model.vertice.VerticeCalculator
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter
import io.antarescircuit.jabbah.io.StringStorable

/**
 * Base of the writable memories. Their content is cleared when execution starts and then optionally
 * loaded from the non-volatile storage and from [dataSource].
 *
 * A shared (bidirectional) data port sends its released (undefined) value only once, since sending it
 * again would revoke the data of parallel memories on the same bus (#270).
 */
abstract class AbstractRAM<T : AddressableVertice>(
    calculator: VerticeCalculator<T>,
) : AbstractAddressable<T>(calculator), NonVolatile {

    override var nonVolatile: Boolean = false

    /** The last address accessed while the memory was selected, displayed as the current address. */
    var currentSelectedAddress: Int = 0

    /** If `true`, the data is written at [getEffectiveDataInput] and read at the data output [getDataPort]. */
    abstract val separateDataPorts: Boolean

    /** Whether the shared data port is currently driven, i.e. not released. */
    protected abstract val isDrivingDataPort: Boolean

    /** The D signal last sent to the net, so that a released shared D is sent once. */
    private var flushedDataSignal: DigitalSignal? = null

    init {
        propagationDelay = AbstractLogicGate.DEFAULT_PROPAGATION_DELAY
    }

    /** Returns the data input DI, or `null` if the data is written at the bidirectional D. */
    open fun getDataInput(): DigitalPort? = null

    /** The port whose data is written into the memory. */
    fun getEffectiveDataInput(): DigitalPort = getDataInput() ?: getDataPort()

    fun read(address: Int): ULong = memory.read(address)

    fun write(address: Int, value: ULong, signalHandler: SignalHandler? = null) {
        val oldValue = memory.read(address)
        memory.write(address, value)
        notifyDataChanged(address, oldValue, value)
        stateChanged(signalHandler)
    }

    /** Drives the data output with [signal], or releases it with an undefined signal. */
    fun setDataOutput(signal: DigitalSignal?, signalHandler: SignalHandler) {
        getDataPort().setOutgoingSignalBuffered(signal ?: DigitalSignalFactory.undefined(dataWidth), signalHandler)
    }

    /** Returns the cell at [address], or an undefined signal if [address] is `null`. */
    fun cellSignal(address: Int?): DigitalSignal =
        if (address != null) {
            DigitalSignalFactory.of(dataWidth, read(address))
        } else {
            DigitalSignalFactory.undefined(dataWidth)
        }

    /** ---- [Addressable] interface */

    override val storesCells: Boolean get() = false

    override val currentAddress: Int get() = currentSelectedAddress

    override val disassemblyWidth: Int get() = 0

    override fun disassemblyAt(address: Int): String = ""

    /** ---- [Storable] */

    override fun write(writer: StoreWriter) {
        super.write(writer)
        writer.writeString("addressBitWidth", addressWidth.customName)
        writer.writeString("dataBitWidth", dataWidth.customName)
        if (nonVolatile) {
            writer.writeBoolean("nonVolatile", nonVolatile)
        }
        if (loadDataSource) {
            writer.writeBoolean("loadDataSource", loadDataSource)
        }
    }

    override fun read(reader: StoreReader) {
        super.read(reader)
        addressWidth = BitWidth.withName(reader.readString("addressBitWidth"))
        dataWidth = BitWidth.withName(reader.readString("dataBitWidth"))
        if (reader.hasAttribute("nonVolatile")) {
            nonVolatile = reader.readBoolean("nonVolatile")
        }
        if (reader.hasAttribute("loadDataSource")) {
            loadDataSource = reader.readBoolean("loadDataSource")
        }
    }

    /** ---- [Actor] interface */

    override fun executionInitializeNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
        super<AbstractAddressable>.executionInitializeNonVolatile(signalHandler, nonVolatileData)
        currentSelectedAddress = 0
        clear()
        if (nonVolatile) {
            nonVolatileData?.let {
                val m = it.getContent("memory")
                if (m is StringStorable) {
                    CompressedMemoryDump.read(memory, m.content)
                }
            }
        }
        if (loadDataSource && StringUtils.isNotBlank(dataSource)) {
            try {
                loadFromDataSource()
                update()
            } catch (e: Exception) {
                BaseModule.eventBus.post(IssueImpl(
                    IssueSeverity.Warning,
                    Translations.getString("RAM.loadDataSource.loadError.txt"),
                    e.message,
                    "$type (ID $id)",
                    null)
                )
            }
        }
        setDataOutput(null, signalHandler)
        flushedDataSignal = null
    }

    override fun executionStoppedNonVolatile(signalHandler: SignalHandler, nonVolatileData: NonVolatileStorable?) {
        super<AbstractAddressable>.executionStoppedNonVolatile(signalHandler, nonVolatileData)
        if (nonVolatile) {
            nonVolatileData?.let {
                it.addChild(
                    NonVolatileStorable(id).apply {
                        setContent("memory", StringStorable(CompressedMemoryDump.write(memory, dataWidth)))
                    }
                )
            }
        }
        clear()
    }

    /** ---- [CalculatingVertice] interface */

    override fun flush(signalHandler: SignalHandler, data: ActorData) {
        val dataSignal = getDataPort().getOutgoingSignal()
        if (isDrivingDataPort || separateDataPorts || SignalUtil.differ(dataSignal, flushedDataSignal)) {
            super.flush(signalHandler, data)
            flushedDataSignal = dataSignal
        }
    }
}

/** Returns the level of a 1-bit signal, or `null` if it is undefined or missing. */
internal fun DigitalSignal?.level(): Boolean? =
    when (this) {
        DigitalSignalFactory.of(true) -> true
        DigitalSignalFactory.of(false) -> false
        else -> null
    }
