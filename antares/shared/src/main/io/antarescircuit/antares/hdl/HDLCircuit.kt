package io.antarescircuit.antares.hdl

import io.antarescircuit.antares.hdl.vhdl.HDLException
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.inout.DigitalCircuitInOut
import io.antarescircuit.antares.model.input.Clock
import io.antarescircuit.antares.model.net.Concentrator
import io.antarescircuit.antares.model.net.Splitter
import io.antarescircuit.antares.model.net.Tunnel
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.web.displayName
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.graph.model.*

/** A representation of a circuit [Graph] suitable for exporting by a HDL creator.*/
class HDLCircuit(
	val circuit: DigitalGraph,
	val elementName: String,
	private val model: HDLModel
) {
	companion object {
		private val LOG by logger(HDLCircuit::class)
	}

	private val _nodes = mutableListOf<AbstractHDLNode>()
	val nodes: List<AbstractHDLNode> get() = _nodes

	private val ports = mutableListOf<HDLPort>()

	private val netMap: MutableMap<Net<*>, HDLNet> = mutableMapOf()

	val name: String get() = circuit.name.value

	val nets: Collection<HDLNet> get() = netMap.values

	val uuid: UUID get() = circuit.uuid

	val portsCount: Int get() = ports.size

	/**
	 * Returns the [HDLPort]s sending a signal into this [HDLCircuit].
	 * From inside, the [HDLPort] is [HDLPort.Direction.OUT], because it defines a value.
	 */
	val inputs: List<HDLPort> get() = ports.filter { it.direction == HDLPort.Direction.OUT }

	/**
	 * Returns the [HDLPort]s sending a signal out of this [HDLCircuit].
	 * From inside, the [HDLPort] is [HDLPort.Direction.IN], because it reads the value to be sent outwards.
	 */
	val outputs: List<HDLPort> get() = ports.filter { it.direction == HDLPort.Direction.IN }

	val inOuts: List<HDLPort> get() = ports.filter { it.direction == HDLPort.Direction.INOUT }

	var entityName: String = elementName
		private set

	init {
		try {
			LOG.debug("Create HDLCircuit for ${circuit.name} (${circuit.uuid.id})")

			createTunnelNets()
			createNodes()

			ensureConnectedInputs()

			for (input in inputs) {
				input.net?.let { net ->
					net.setIsInput(input.name)
					if (net.isInOutNet) {
						input.setInOut()
					}
				}
			}
			for (output in outputs) {
				output.net?.let { net ->
					if (net.needsVariable) {
						net.setIsOutput(output.name, net.inputs.size == 1)
					}
					if (net.isInOutNet) {
						output.setInOut()
					}
				}
			}
			// Bind in/out pins to their nets, which are otherwise left as unconnected internal signals
			for (inOut in inOuts) {
				inOut.net?.let { net ->
					if (StringUtils.isBlank(net.name)) {
						net.setIsInput(inOut.name)
					} else {
						// The net is already bound to another circuit pin; exporting would leave this pin floating
						throw HDLException(Translations.getString("antares.hdl.inOutSharesNet.error.txt", inOut.name, net.name))
					}
				}
			}

			nameNets()
		} catch (e: HDLException) {
			throw e.locatedIn(circuit)
		}
	}

	private fun createNodes() {
		for (elem in circuit.elements.filterIsInstance<Vertice>()) {
			try {
				createNode(elem)
			} catch (e: HDLException) {
				throw e.locatedIn(circuit, elem)
			}
		}
	}

	private fun createNode(elem: Vertice) {
		if (elem is DigitalCircuitInOut) {
			val port = elem.getPort<Any>() as DigitalPort
			when (elem.portType) {
				PortType.INPUT -> addPort(HDLPort(elem.name!!, HDLPort.Direction.OUT, getHDLNetOfPort(port), port.bitWidth))
				PortType.OUTPUT -> addPort(HDLPort(elem.name!!, HDLPort.Direction.IN, getHDLNetOfPort(port), port.bitWidth))
				PortType.INOUT -> addPort(HDLPort(elem.name!!, HDLPort.Direction.INOUT, getHDLNetOfPort(port), port.bitWidth))
			}
		} else if (elem is Clock) {
			if (StringUtils.isBlank(elem.name)) {
				throw HDLException(Translations.getString("antares.vhdl.missingClockName.error.txt"))
			}
			addPort(HDLPort(elem.name!!, HDLPort.Direction.OUT, getHDLNetOfPort(elem.getPort<DigitalSignal>() as DigitalPort), BitWidth.BW_1))
		} else if (elem is Concentrator) {
			_nodes.add(ManyToOneNode(model.createNode(elem, this), elem.bitWidth, elem.branchCount))
		} else if (elem is Splitter) {
			_nodes.add(OneToManyNode(model.createNode(elem, this), elem.bitWidth, elem.branchCount))
		} else if (isRealElement(elem)) {
			_nodes.add(model.createNode(elem, this))
		}
	}

	private fun isRealElement(vertice: Vertice): Boolean {
		return vertice !is Tunnel
	}

	fun getHDLNetOfPort(port: DigitalPort): HDLNet? =
		port.net?.let { netMap.getOrPut(it) { HDLNet(bitWidth = port.bitWidth) } }

	/** Returns the [HDLPort] with the specified [name], compared case-insensitively unless [ignoreCase] is `false`. */
	fun getPort(name: String, ignoreCase: Boolean = true): HDLPort? = ports.firstOrNull { it.name.equals(name, ignoreCase) }

	private fun addPort(port: HDLPort) {
		ports.add(port)
	}

	private fun nameNets() {
		var index = 0
		netMap.values.filter { StringUtils.isBlank(it.name) }.forEach {
			it.name = "s${index++}"
		}
	}

	fun rename(renaming: HDLRenaming) {
		ports.forEach { it.rename(renaming) }
		nets.forEach { it.rename(renaming) }
		nodes.forEach { it.rename(renaming) }
		entityName = renaming.checkName(entityName)

		try {
			checkUniqueNames(ports.map { it::name }, renaming.isCaseSensitive)
			checkUniqueNames(nets.toSet().map { it::name }, renaming.isCaseSensitive)
		} catch (e: HDLException) {
			throw e.locatedIn(circuit)
		}
	}

	/**
	 * Pre-allocates [HDLNet]s for all [Tunnel]s such that all [Tunnel]s with the same name
	 * end up with a single [HDLNet] connecting all related [Net]s.
	 */
	private fun createTunnelNets() {
		circuit.elements
			.filterIsInstance<Tunnel>()
			.filter { StringUtils.isNotEmpty(it.name)}
			.forEach { tunnel ->
				val visibleNet = tunnel.visiblePort.net
				if (visibleNet != null) {
					if (netMap[visibleNet] == null) {
						createTunnelNet(tunnel, HDLNet(bitWidth = tunnel.invisiblePort.bitWidth), mutableSetOf())
					}
				}
			}
	}

	private fun createTunnelNet(tunnel: Tunnel, hdlNet: HDLNet, visitedTunnels: MutableSet<Tunnel>) {
		if (visitedTunnels.contains(tunnel)) {
			return
		}
		visitedTunnels.add(tunnel)

		val visibleNet = tunnel.visiblePort.net
		if (visibleNet != null) {

			if (netMap[visibleNet] == null) {
				netMap[visibleNet] = hdlNet
			}

			// Expand to other Tunnels with the same name
			circuit.elements
				.filterIsInstance<Tunnel>()
				.filter { it !== tunnel && it.name == tunnel.name }
				.forEach { createTunnelNet(it, hdlNet, visitedTunnels) }

			// Expand to other Tunnels at the visible Port
			visibleNet.ports
				.filter { it !== tunnel.visiblePort && it.owner is Tunnel }
				.map { it.owner as Tunnel }
				.forEach { createTunnelNet(it, hdlNet, visitedTunnels) }
		}
	}

	/** Names differing only in case are considered equal for case-insensitive languages such as VHDL. */
	private fun checkUniqueNames(nameProviders: Collection<() -> String>, caseSensitive: Boolean) {
		val names = mutableSetOf<String>()
		nameProviders.forEach {
			val name = it()
			if (!names.add(if (caseSensitive) name else name.lowercase())) {
				// The pin or clock of that name, if any, to show to the user
				val element = circuit.elements.filterIsInstance<Vertice>().firstOrNull { v -> v.name.equals(name, ignoreCase = !caseSensitive) }
				throw HDLException(Translations.getString("antares.vhdl.nonUniqueName.error.txt", name), element, circuit)
			}
		}
	}

	private fun ensureConnectedInputs() {
		circuit.elements
			.filterIsInstance<Vertice>()
			.firstOrNull { it.hasUnconnectedInput }?.let {
				throw HDLException(
					Translations.getString("antares.vhdl.unconnectedInput.error.txt", displayName(it.type), displayName(circuit.name.value)),
					it, circuit,
				)
			}
	}
}