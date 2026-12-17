package io.antarescircuit.jabbah.graph.view.net.netview

import io.antarescircuit.jabbah.base.collection.ImmutableList
import io.antarescircuit.jabbah.base.collection.toImmutableList
import io.antarescircuit.jabbah.draw.graphics.PredefinedColor
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.model.net.NetImpl
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.NetView
import io.antarescircuit.jabbah.graph.view.NetViewElement
import io.antarescircuit.jabbah.graph.view.net.node.NodeView
import io.antarescircuit.jabbah.io.*
import kotlin.reflect.KClass

/**
 * A standard implementation of the [NetView] interface.
 * @param T the type of signal that the [Net] forwards.
 */
class NetViewImpl<T : Any>(
	override var net: Net<T> = NetImpl(),
	style: NetViewStyle = NetViewStyle.LINE,
	customColor: PredefinedColor? = null,
	private val styleProvider: StyleProvider = DrawStyleModule.styleProvider
) : AbstractStorable(), NetView<T> {

	private val elements = mutableListOf<NetViewElement<T>>()

	/** ---- [NetView] interface */

	override fun clone(): NetViewImpl<T> =
		NetViewImpl(net, style, customColor)

	override var style: NetViewStyle = style
		set(value) {
			field = value
			elements.forEach { it.handleNetViewStyleChanged() }
		}

	override var customColor: PredefinedColor? = customColor
		set(value) {
			if (field != value) {
				field = value
				elements.forEach { it.customColor = customColor }
			}
		}

	override val size: Int get() = elements.size

	override val isEmpty: Boolean get() = elements.isEmpty()

	override fun add(elem: NetViewElement<T>) {
		if (!elements.contains(elem)) {
			elem.netView = this
			elements.add(elem)
			elem.handleNetViewStyleChanged()
			elem.customColor = customColor
		}
	}

	override fun remove(elem: NetViewElement<T>) {
		if (!elements.contains(elem)) {
			return
		}
		elements.remove(elem)
		elem.netView = null
	}

	override fun getElements(): ImmutableList<NetViewElement<T>> = elements.toImmutableList()

	override fun collectConnectedVerticeViews(type: KClass<*>, result: MutableSet<Component>) {
		elements.forEach { it.collectConnectedVerticeViews(type, result) }
	}

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		writer.writeInt("modelId", writer.provideIdentity(net))
		writer.writeString("style", style.customName)
		customColor?.let { writer.writeString("color", it.name) }
	}

	override fun read(reader: StoreReader) {
		style = NetViewStyle.withName(reader.readString("style"))
		if (reader.hasAttribute("color")) {
			customColor = styleProvider.predefinedColorProvider.withIdName(reader.readString("color"))
		}
		val modelId = reader.readInt("modelId")
		if (modelId >= 0) {
			// There are files out there with "modelId=-1" due to a bug in an older version
			reader.requestResolution(this, Reference(
				name = "modelId",
				referenceId = modelId,
				resolveAfter = listOf(modelId)))
		}
	}

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		if (reference.name == "modelId") {
			referenceResolver.getStorable<Net<T>>(reference.referenceId)?.let { net = it }
		}
	}

	override fun splitOff(ports: Set<Port<T>>): NetView<T> {
		val newNet = net.splitOff(ports)
		val newNetView = NetViewImpl(newNet, style, customColor, styleProvider)
		val connected = connectedWithAnyPort(ports)
		elements.toList().forEach {
			if (connected(it)) {
				it.net = newNet
				it.netView?.remove(it)
				newNetView.add(it)
			}
		}
		return newNetView
	}

	/**
	 * Tells for each element whether it is connected with any of [ports], like [NetViewElement.isConnectedWithAnyPort],
	 * but traverses each connected part of this net only once instead of once per element.
	 */
	private fun connectedWithAnyPort(ports: Set<Port<T>>): (NetViewElement<T>) -> Boolean {
		val visited = mutableSetOf<EdgeView<T>>()
		val connectedEdges = mutableSetOf<EdgeView<T>>()
		var nodeEdges: NodeEdgeIndex? = null
		for (edge in elements.filterIsInstance<EdgeView<T>>()) {
			if (edge in visited) continue
			val traversal = NetViewTraversal<T>(nodeEdges = nodeEdges)
			edge.traverse(traversal)
			nodeEdges = traversal.nodeEdges
			visited.addAll(traversal.edgeViews)
			if (traversal.ports.any { it in ports }) connectedEdges.addAll(traversal.edgeViews)
		}
		return { element ->
			when (element) {
				is EdgeView<T> -> element in connectedEdges
				// Nodes are connected through their edges, which the traversals indexed if there are any
				is NodeView<T> -> nodeEdges?.get(element)?.any { it in connectedEdges } ?: false
				else -> element.isConnectedWithAnyPort(ports)
			}
		}
	}

	override fun combine(other: NetView<T>) {
		// Combine Nets
		net.combine(other.net)

		other.getElements().forEach {
			it.net = net
		}

		// Combine NetViews
		for (element in other.getElements().toList()) {
			other.remove(element)
			add(element)
		}
	}
}