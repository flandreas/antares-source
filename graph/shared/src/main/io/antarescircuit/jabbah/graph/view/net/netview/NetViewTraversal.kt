package io.antarescircuit.jabbah.graph.view.net.netview

import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.NetView
import io.antarescircuit.jabbah.graph.view.net.node.NodeView

/**
 * The cumulative result of traversing a [NetView] in order to collect all its [Port]s.
 * @property [ports] the collected [Port]s
 * @property [edgeViews] the visited [EdgeView]s used to avoid endless recursion
 * @property [nodeEdges] the [EdgeView]s of each [NodeView], see [edgeViewsOf]
 */
data class NetViewTraversal<T: Any>(
    val ports: MutableSet<Port<T>> = mutableSetOf(),
    val edgeViews: MutableSet<EdgeView<T>> = mutableSetOf(),
    var nodeEdges: NodeEdgeIndex? = null,
) {

    /**
     * The [EdgeView]s connected to [node] in [graphView]. Indexes the graph's edges on first use, so traversing a
     * net doesn't scan all edges for every node (which made deleting large circuits take minutes).
     */
    fun edgeViewsOf(node: NodeView<T>, graphView: GraphView): List<EdgeView<T>> {
        val index = nodeEdges ?: NodeEdgeIndex(graphView).also { nodeEdges = it }
        @Suppress("UNCHECKED_CAST") // all connected EdgeViews carry the same type of signal
        return index[node] as List<EdgeView<T>>
    }
}

/** The [EdgeView]s of each [NodeView] of a [GraphView] at the time of creation. */
class NodeEdgeIndex(graphView: GraphView) {

    private val edges = mutableMapOf<NodeView<*>, MutableList<EdgeView<*>>>()

    init {
        for (edge in graphView.getEdgeViews()) {
            val origin = edge.origin?.connectableView as? NodeView<*>
            val destination = edge.destination?.connectableView as? NodeView<*>
            origin?.let { edges.getOrPut(it) { mutableListOf() }.add(edge) }
            if (destination != null && destination !== origin) edges.getOrPut(destination) { mutableListOf() }.add(edge)
        }
    }

    operator fun get(node: NodeView<*>): List<EdgeView<*>> = edges[node] ?: emptyList()
}
