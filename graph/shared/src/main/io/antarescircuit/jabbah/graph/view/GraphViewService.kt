package io.antarescircuit.jabbah.graph.view

import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.model.DrawingService
import io.antarescircuit.jabbah.edit.model.DrawingServiceImpl
import io.antarescircuit.jabbah.graph.view.connect.GraphViewConnectService
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.graph.view.oscilloscope.OscilloscopeView

interface GraphViewService : DrawingService

open class GraphViewServiceImpl(
    protected val connectService: GraphViewConnectService = GraphViewModule.graphViewConnectService
) : DrawingServiceImpl(), GraphViewService {

    override fun delete(components: List<Component>, drawing: Drawing<*>) {
        if (components.isEmpty()) return

        val graphView = drawing as? GraphView
        // Unconnect all deleted vertices in a single pass over edge views instead of O(V * E).
        var deletedVertices: HashSet<VerticeView<*>>? = null
        var hasOscilloscope = false
        for (i in 0 until components.size) {
            val component = components[i]
            if (component is VerticeView<*>) {
                if (deletedVertices == null) deletedVertices = HashSet()
                deletedVertices.add(component)
            }
            if (component is OscilloscopeView) {
                hasOscilloscope = true
            }
        }
        if (deletedVertices != null && graphView != null) {
            val edgeViews = graphView.getEdgeViews()
            for (i in 0 until edgeViews.size) {
                val ev = edgeViews[i]
                if (ev.origin?.connectableView in deletedVertices) {
                    connectService.unconnectEdgeViewOrigin(ev)
                }
                if (ev.destination?.connectableView in deletedVertices) {
                    connectService.unconnectEdgeViewDestination(ev)
                }
            }
        }

        for (i in 0 until components.size) {
            val component = components[i]
            if (component is EdgeView<*> && component.parent === drawing) {
                // Might have been joined away by a previous removal of another EdgeView
                unconnectDeletedEdgeView(component)
            }
        }

        // Build remaining set and wrapper index in one O(N) pass over drawing.drawables.
        val drawables = drawing.drawables
        val remaining = HashSet<Any>(drawables.size * 2)
        var wrappers: HashMap<Component, GraphElementViewWrapper>? = null
        for (i in 0 until drawables.size) {
            val d = drawables[i]
            remaining.add(d)
            if (d is GraphElementViewWrapper) {
                val wrapped = d.component
                if (wrapped != null) {
                    if (wrappers == null) wrappers = HashMap()
                    wrappers[wrapped] = d
                }
            }
        }
        val toDelete = ArrayList<Component>(components.size)
        for (i in 0 until components.size) {
            val component = components[i]
            if (component in remaining) {
                toDelete.add(wrappers?.get(component) ?: component)
            }
        }

        super.delete(toDelete, drawing)

        if (hasOscilloscope && graphView != null) {
            GraphViewModule.oscilloscopeViewService.handleOscilloscopeDeleted(graphView = graphView)
        }
    }

    private fun unconnectDeletedEdgeView(edgeView: EdgeView<*>) {
        connectService.unconnect(edgeView)
    }
}