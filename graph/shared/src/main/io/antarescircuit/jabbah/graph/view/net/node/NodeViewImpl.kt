package io.antarescircuit.jabbah.graph.view.net.node

import io.antarescircuit.jabbah.base.HierarchyVisitor
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.RectangularShape
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.Drawable
import io.antarescircuit.jabbah.draw.drawable.Locatable
import io.antarescircuit.jabbah.draw.drawable.Rotatable
import io.antarescircuit.jabbah.draw.drawable.RotationDirection
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Snappable
import io.antarescircuit.jabbah.edit.SnappableX
import io.antarescircuit.jabbah.edit.SnappableY
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.model.net.NetImpl
import io.antarescircuit.jabbah.graph.view.*
import io.antarescircuit.jabbah.graph.view.net.edge.EdgeViewConnectionGeometry
import io.antarescircuit.jabbah.graph.view.net.netview.AbstractNetViewElement
import io.antarescircuit.jabbah.graph.view.net.netview.NetViewStyle
import io.antarescircuit.jabbah.graph.view.net.netview.NetViewStyling
import io.antarescircuit.jabbah.graph.view.net.netview.NetViewTraversal
import io.antarescircuit.jabbah.graph.view.port.PortView
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreReader
import io.antarescircuit.jabbah.io.StoreWriter
import kotlin.reflect.KClass


/**
 * A standard [NodeView] implementation.
 * @param <T> the type of signal that this [NodeView] carries
 */
open class NodeViewImpl<T : Any>(
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	net: Net<T> = NetImpl(),
	netViewStyle: NetViewStyle? = null
) : AbstractNetViewElement<T>(styleProvider, net), NodeView<T> {

	companion object {
		private const val TYPE = "Node"
	}

	override var styling: NetViewStyling = NetViewStyle.LINE.createNodeViewStyling(styleProvider, this)

	init {
		if (netViewStyle != null) {
			styling = netViewStyle.createNodeViewStyling(styleProvider, this)
		}
	}

	override fun toString(): String = "NodeView id=$id"

	/** ---- [Locatable] interface */

	override var location: Point2D = Point2D.ZERO
		set(value) {
			field = value
			updateGeometry()
		}

	/** ---- [Rotatable] interface */

	override fun isRotatableWith(selection: Collection<*>): Boolean =
		getEdgeViews().all { selection.contains(it) }

	override fun rotate(direction: RotationDirection, pivot: Point2D?) {
		pivot?.let {
			location = direction.rotation.rotatePointAround(it, location)
		}
	}

	/** ---- [Snappable] interface */

	override val snappableX: Array<SnappableX> get() = emptyArray()

	override val snappableY: Array<SnappableY> get() = emptyArray()

	/** ---- [NetViewElement] interface */

	override fun traverse(traversal: NetViewTraversal<T>) {
		val graphView = parent as? GraphView ?: return
		traversal.edgeViewsOf(this, graphView).forEach { it.traverse(traversal) }
	}

	override fun isConnectedWithAnyPort(ports: Set<Port<T>>): Boolean =
		getEdgeViews().any { it.isConnectedWithAnyPort(ports) }

	override fun handleNetViewStyleChanged() {
		invalidate()
		styling = netView!!.style.createNodeViewStyling(styleProvider, this)
		styling.updateBoundingBox()
		invalidate()
		validate()
	}

	override fun collectConnectedVerticeViews(type: KClass<*>, result: MutableSet<Component>) { }

	/** ---- [GraphElementView] interface */

	override val isFullyConnected: Boolean get() = true

	/** ---- [NodeView] interface */

	override fun anyEdgeViewContainsPoint(x: Double, y: Double, excludedEdgeView: EdgeView<*>?): Boolean {
		val incomingCV = getIncomingEdgeView()
		if (incomingCV != null && incomingCV !== excludedEdgeView && incomingCV.polyline.findSegment(x, y, 1) != null) {
			return true
		}
		for (outgoingCV in getOutgoingEdgeViews()) {
			if (outgoingCV !== excludedEdgeView && outgoingCV.polyline.findSegment(x, y, 1) != null) {
				return true
			}
		}
		return false
	}

	override fun getOutgoingEdgeViews(): List<EdgeView<T>> {
		if (parent == null) {
			return emptyList()
		}
		val edgeViews = (parent as GraphView).getEdgeViews()
		return edgeViews
			.filter { it.origin?.connectableView === this }
			.map {
				@Suppress("UNCHECKED_CAST") // all connected EdgeViews must carry the same type of signal
				it as EdgeView<T>
			}
	}

	override fun getEdgeViews(): List<EdgeView<T>> {
		val graphView = parent as? GraphView ?: return emptyList()
		val result = ArrayList<EdgeView<T>>(4)
		for (drawable in graphView.getEdgeViews()) {
			if (drawable.origin?.connectableView === this || drawable.destination?.connectableView === this) {
				@Suppress("UNCHECKED_CAST") // all connected EdgeViews must carry the same type of signal
				result.add(drawable as EdgeView<T>)
			}
		}
		return result
	}

	override fun getEdgeView(direction: Direction): EdgeView<T>? {
		val inEv = getIncomingEdgeView()
		if (inEv != null && inEv.getSegmentDirection(inEv.segmentPointCount - 2) == direction.opposite()) {
			return inEv
		}

		return getOutgoingEdgeViews().firstOrNull { it.getSegmentDirection(0) == direction }
	}

	override fun getIncomingEdgeView(): EdgeView<T>? {
		val edgeViews = (parent as GraphView).getEdgeViews()
		return edgeViews
			.filter { it.destination?.connectableView === this }
			.map {
				@Suppress("UNCHECKED_CAST") // all connected EdgeViews must carry the same type of signal
				it as EdgeView<T>
			}
			.firstOrNull()
	}

	/** ---- [Component] */

	override val type: String get() = TYPE

	override val deletable: Boolean get() = getEdgeViews().isEmpty()

	/** ---- [Drawable] interface */

	override val boundingBox: RectangularShape get() = styling.boundingBox

	override fun accept(visitor: HierarchyVisitor): Boolean {
		if (visitor.visitEnter(this)) {
			val outIter = getOutgoingEdgeViews().iterator()
			while (outIter.hasNext()) {
				if (!outIter.next().accept(visitor)) {
					break
				}
			}
		}
		return visitor.visitLeave(this)
	}

	override fun draw(context: DrawContext) {
		styling.draw(context)
	}

	override fun contains(x: Double, y: Double): Boolean {
		return boundingBox.contains(x, y)
	}

	/** ---- [Storable] interface */

	override fun write(writer: StoreWriter) {
		super.write(writer)
		writer.writePoint("location", location)
	}

	override fun read(reader: StoreReader) {
		super.read(reader)
		location = reader.readPoint("location")
	}

	override fun resolutionDone() {
		super<AbstractNetViewElement>.resolutionDone()
		invalidate()
		styling.updateBoundingBox()
	}

	/** ---- [ConnectableView] */

	override fun getPortConnectionPoint(port: Port<*>?): Point2D = location

	override fun getUnconnectedPortConnectionPoint(port: Port<*>): Point2D = location

	override fun getPortConnectionLayoutDirections(edgeView: EdgeView<*>, port: Port<*>?, refPoint: Point2D?): Set<Direction> {
		if (refPoint == null) {
			return mutableSetOf(Direction.SOUTH)
		}

		val occupiedDirections = directionsOfEdgeViewsOtherThan(edgeView)
		val prefHorizontalDirections = mutableSetOf<Direction>()
		val prefVerticalDirections = mutableSetOf<Direction>()

		when {
			refPoint.x == location.x -> {
				prefVerticalDirections.add(Direction.NORTH)
				prefVerticalDirections.add(Direction.SOUTH)
			}
			refPoint.x > location.x -> prefHorizontalDirections.add(Direction.EAST)
			else -> prefHorizontalDirections.add(Direction.WEST)
		}

		when {
			refPoint.y == location.y -> {
				prefHorizontalDirections.add(Direction.WEST)
				prefHorizontalDirections.add(Direction.EAST)
			}
			refPoint.y > location.y -> prefVerticalDirections.add(Direction.SOUTH)
			else -> prefVerticalDirections.add(Direction.NORTH)
		}

		prefHorizontalDirections.removeAll(occupiedDirections)
		prefVerticalDirections.removeAll(occupiedDirections)

		val result = mutableSetOf<Direction>()
		result.addAll(prefVerticalDirections)
		result.addAll(prefHorizontalDirections)

		if (result.isEmpty()) {
			return mutableSetOf(Direction.SOUTH)
		}

		return result
	}

	override fun getPort(portId: Int): Port<*>? {
		return null
	}

	override fun <G : Any> handleConnect(edgeView: EdgeView<G>, port: Port<G>?, geometry: EdgeViewConnectionGeometry) {
		connectedEdgeViews.add(edgeView)
	}

	override fun <G : Any> handleUnconnect(edgeView: EdgeView<G>, port: Port<G>?, lockEndpoint: Boolean) {
		// Still connected at its other end, e.g. a loop
		if (edgeView.origin?.connectableView !== this || edgeView.destination?.connectableView !== this) {
			connectedEdgeViews.remove(edgeView)
		}
	}

	override fun <G : Any> getPortView(port: Port<G>): PortView<G>? {
		return null
	}

	/** ---- [NodeViewImpl] */

	private fun updateGeometry() {
		invalidate()
		styling.updateBoundingBox()
		invalidate()
		update()
	}

	/**
	 * The [EdgeView]s that connected to this [NodeViewImpl], a superset of the connected ones: a quick alternative
	 * to [getEdgeViews], which searches the whole [GraphView], where order doesn't matter.
	 */
	private val connectedEdgeViews = LinkedHashSet<EdgeView<*>>()

	/** Collects valid outgoing directions by checking all connected [EdgeView] excluding a particular one. */
	private fun directionsOfEdgeViewsOtherThan(excludedEdgeView: EdgeView<*>): Set<Direction> {
		val directions = mutableSetOf<Direction>()
		for (ev in connectedEdgeViews) {
			if (ev !== excludedEdgeView && ev.parent === parent && (ev.origin?.connectableView === this || ev.destination?.connectableView === this)) {
				if (ev.origin?.connectableView === this) {
					// Outgoing
					val segmentDirection = ev.getSegmentDirection(0)
					if (segmentDirection != null) {
						directions.add(segmentDirection)
					}
				} else {
					// Incoming: Excluded Direction is the opposite of the incoming segment
					val segmentDirection = ev.getSegmentDirection(ev.segmentPointCount - 2)
					if (segmentDirection != null) {
						directions.add(segmentDirection.opposite())
					}
				}
			}
		}
		return directions
	}
}