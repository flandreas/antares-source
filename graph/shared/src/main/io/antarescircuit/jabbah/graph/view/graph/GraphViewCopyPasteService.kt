package io.antarescircuit.jabbah.graph.view.graph

import io.antarescircuit.jabbah.graph.model.net.NetImpl
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.draw.View
import io.antarescircuit.jabbah.draw.drawable.Movable
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.DrawingView
import io.antarescircuit.jabbah.edit.SnapResult
import io.antarescircuit.jabbah.edit.model.CopyPasteService
import io.antarescircuit.jabbah.edit.model.PasteInfo
import io.antarescircuit.jabbah.graph.GraphStorable
import io.antarescircuit.jabbah.graph.model.GraphPort
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.model.vertice.GraphPortName
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.NetViewElement
import io.antarescircuit.jabbah.graph.view.VerticeView
import io.antarescircuit.jabbah.graph.view.connect.GraphViewConnectService
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.graph.view.net.node.NodeView
import io.antarescircuit.jabbah.io.*
import kotlin.math.max

class GraphViewCopyPasteService(
	private val typeMap: TypeMap = IOModule.typeMap,
	private val connectService: GraphViewConnectService = GraphViewModule.graphViewConnectService
) : CopyPasteService() {

	companion object {
		private val LOG by logger(GraphViewCopyPasteService::class)

		private const val DEFAULT_DISTANCE_FACTOR = 3
	}

	/** Remembers the ID of the first copied [Component] in order to repeat dislocations for consecutive pastes. */
	private var origAnchorComponentId: Int? = null

	/**
	 * The first pasted [Component] after copying [origAnchorComponentId]. Used for locating future pastes from the same
	 * copy with equal offsets (aka "Array mode").
	 */
	private var pastedAnchorComponentId: Int? = null

	/**
	 * Tracks the number of consecutive pasts without an intermediate copy. Used to produce
	 * equal dislocations (aka "Array mode").
	 */
	private var pasteCount: Int = 0

	/** If set, pasting in "Array mode" is displayed. It gets set after the first paste outside the visible area.*/
	private var pasteAtMouseLocation: Boolean = false

	/**
	 * Where (model coordinates) the next end-user paste centers its content, e.g. the point where a context menu
	 * was opened ("Paste here"). The caller sets it just for that paste.
	 */
	var pasteLocation: Point2D? = null

	override fun reset() {
		origAnchorComponentId = null
		pastedAnchorComponentId = null
		pasteCount = 0
	}

	override fun decrementPasteCount() {
		pasteCount = max(0, pasteCount - 1)
	}

	override fun copy(componentIds: Collection<Int>, drawing: Drawing<*>): String {
		try {
			val contents = XmlStrings.write { xmlWriter ->
				val writer = StoreXmlWriter(
					xmlWriter,
					typeMap,
					GlobalIdentityCreator()
				) { c, isToplevel -> c !is Component || !isToplevel || componentIds.contains(c.id) && c.copyable }

				if (drawing is GraphView) {
					writer.writeStorable(GraphStorable(drawing))
				} else {
					writer.writeStorable(drawing)
				}
			}

			origAnchorComponentId = componentIds.iterator().next()
			pastedAnchorComponentId = null
			pasteCount = 1
			pasteAtMouseLocation = false

			return contents
		} catch(e: Exception) {
			LOG.error("Error while copying Components to clipboard: ${e.message}")
			throw RuntimeException(e)
		}
	}

	override fun paste(contents: String, view: DrawingView<Component, Drawing<Component>>): PasteInfo {
		val origAnchorComponent = origAnchorComponentId?.let { view.drawing.getWithId(it) }

		var dislocation: Point2D? = null
		if (origAnchorComponent != null && pastedAnchorComponentId != null) {
			val pastedAnchorComponent = view.drawing.getWithId(pastedAnchorComponentId!!)
			if (pastedAnchorComponent != null) {
				pasteCount++
				dislocation = pastedAnchorComponent.location.subtract(origAnchorComponent.location).multiply(pasteCount.toDouble())
			}
		}

		if (dislocation == null) {
			dislocation = Point2D(
				DEFAULT_DISTANCE_FACTOR * view.grid.distance,
				DEFAULT_DISTANCE_FACTOR * view.grid.distance)
		}

		return pasteImpl(contents, view.drawing, dislocation, view, adjustDislocation = true)
	}

	override fun paste(contents: String, drawing: Drawing<Component>, dislocation: Point2D, view: DrawingView<*,*>): PasteInfo =
        pasteImpl(contents, drawing, dislocation, view, adjustDislocation = false)

	private fun pasteImpl(
		contents: String,
		drawing: Drawing<Component>,
		dislocation: Point2D,
		view: DrawingView<*,*>,
		adjustDislocation: Boolean
	): PasteInfo {

		lateinit var copy: Storable
		lateinit var copyDrawing: Drawing<*>

		try {
			val reader = StoreXmlReader(XmlStrings.reader(contents), typeMap)

			copy = reader.readStorable()

			copyDrawing = when (copy) {
				is GraphStorable -> copy.graphView
				is Drawing<*> -> copy
				else -> throw IllegalArgumentException("expecting pasted contents to be of type 'Drawing'")
			}
		} catch (_: Exception) {
			throw IllegalArgumentException("expecting pasted contents to be of type 'Drawing'")
		}

		var pastedAnchorComponent: Component? = null
		for (c in copyDrawing.drawables) {
			if (pastedAnchorComponentId == null && getOrigAnchorComponent(drawing)?.location == c.location) {
				pastedAnchorComponent = c
			}
		}

		if (copy is GraphStorable) {
			val graphView = copy.graphView

			// Check GraphType
			if (graphView.graph?.type != (drawing as GraphView).graph?.type) {
				throw IllegalArgumentException("cannot paste: incompatible GraphTypes")
			}

			cleanupDanglingNodeViews(graphView)
			cleanupNets(graphView)
			disconnectVerticesFromNetsWithoutEdgeView(graphView)
		}

		val effDislocation = if (adjustDislocation) {
			effectiveDislocation(copyDrawing, dislocation, view)
		} else {
			dislocation
		}

		Movable.moveBy(copyDrawing.drawables, effDislocation)

		// First pass: Force possible errors before starting to alter Drawing.
		// If this produces an exception, the Drawing is still left unchanged.
		copyDrawing.drawables.reversed().forEach { c ->
			if (c is GraphElementView<*>) {
				(drawing as? GraphView)?.graph?.let {
					c.model.graphParamsChanged(it)
				}
			}
		}
		(drawing as? GraphView)?.graph?.let { graph ->
			val graphPorts = copyDrawing.drawables.mapNotNull { (it as? GraphElementView<*>)?.model as? GraphPort<*> }
			GraphPortName.renumberPasted(graphPorts, graph)
		}
		// Second pass: Alter Drawing by adding Components
		copyDrawing.drawables.reversed().forEach { c ->
			c.beforePaste(drawing)
			drawing.add(c)
		}

		if (pastedAnchorComponent != null) {
			pastedAnchorComponentId = pastedAnchorComponent.id
		}

		return PasteInfo(copyDrawing.drawables.map { it.id }, effDislocation)
	}

	private fun snap(p: Point2D, drawing: Drawing<*>, view: DrawingView<*,*>): Point2D {
		if (!drawing.drawables.isEmpty()) {
			val snapResult = SnapResult()
			with (drawing.drawables.first().location.add(p)) {
				view.grid.snap(x, y, snapResult)
			}
			return p.add(snapResult.dx, snapResult.dy)
		}
		return p
	}

	/** Place pasted components at mouse location if standard dislocation would place them outside the visible area.*/
    private fun effectiveDislocation(copyDrawing: Drawing<*>, dislocation: Point2D, view: DrawingView<*,*>): Point2D {
        if (copyDrawing.drawables.isEmpty()) {
            return dislocation
        }

		pasteLocation?.let {
			pasteAtMouseLocation = true
			return snap(it.subtract(copyDrawing.boundingBox.center), copyDrawing, view)
		}

        if (!pasteAtMouseLocation && viewContains(view.modelToView(copyDrawing.boundingBox.center.add(dislocation)), view)) {
            // Dislocated content center is inside visible area
            LOG.debug("Dislocated content center is inside visible area, use standard dislocation")
            return dislocation
        }

        // Dislocated content center would be outside visible area: Check other options
        if (viewContains(view.canvas.mouseLocation, view)) {
            // Mouse is inside visible view area: Place at mouse location
            LOG.debug("Mouse is inside visible view area: Place at mouse location")
			pasteAtMouseLocation = true
            return snap(
				view.viewToModel(view.canvas.mouseLocation).subtract(copyDrawing.boundingBox.center),
				copyDrawing,
				view
			)
        }

        // Mouse is outside visible view area: Place at center of visible area
        LOG.debug("Mouse is outside visible view area: Place at center of visible area")
		pasteAtMouseLocation = true
        return snap(
			view.viewToModel(view.center).subtract(copyDrawing.boundingBox.center),
			copyDrawing,
			view
		)
    }

	private fun viewContains(p: Point2D, view: View<*>): Boolean =
		p.xInt >= 0 && p.yInt >= 0 && p.xInt < view.width && p.yInt < view.height

	private fun getOrigAnchorComponent(drawing: Drawing<Component>): Component? =
		origAnchorComponentId?.let { drawing.getWithId(it) }

	/**
	 * Unconnects the [Port]s of all [VerticeView]s not contained in the [GraphView] from
	 * the [Net]s they are connected with.
	 */
	/** The models shown by [graphView]; a set instead of [GraphView.getElementViews] per model, which scans all views. */
	private fun viewedModels(graphView: GraphView): Set<Any?> = graphView.drawables.mapTo(HashSet()) { it.model }

	private fun cleanupNets(graphView: GraphView) {
		val viewed = viewedModels(graphView)
		graphView.drawables
			.filterIsInstance<NetViewElement<*>>()
			.mapNotNullTo(LinkedHashSet()) { it.net }
			.forEach { net ->
				net.ports.toList().forEach { port ->
					if (port.owner != null && port.owner !in viewed) {
						net.unconnect(port)
					}
				}
				(net as? NetImpl<*>)?.removeUnresolvedPorts { it !in viewed }
			}
	}

	private fun disconnectVerticesFromNetsWithoutEdgeView(graphView: GraphView) {
		val viewed = viewedModels(graphView)
		graphView.getVerticeViews().forEach { vv ->
			vv.getPortViews().forEach { pv ->
				if (pv.port.net != null) {
					if (pv.port.net !in viewed) {
						pv.port.disconnect()
						pv.handleUnconnect(null)
					}
				}
			}
		}
	}

	private fun cleanupDanglingNodeViews(graphView: GraphView) {
		var done = false
		while (!done) {
			val nodeViews = graphView.drawables.filterIsInstance<NodeView<*>>().toList()
			done = !cleanedUpDanglingNodeViews(nodeViews, graphView)
		}
	}

	private fun cleanedUpDanglingNodeViews(nodeViews: List<NodeView<*>>, graphView: GraphView): Boolean {
		for (nodeView in nodeViews) {
			val edgeViewCount = nodeView.getEdgeViews().size
			if (edgeViewCount < 3) {
				connectService.removeNodeView(graphView, nodeView)
			}
			if (edgeViewCount in 1..2) {
				return true
			}
		}
		return false
	}
}