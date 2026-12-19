package io.antarescircuit.jabbah.graph.ui.scenario

import io.antarescircuit.jabbah.base.ActionWrapperSwing
import io.antarescircuit.jabbah.base.StringUtils
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.event.EventHandler
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.swing.JTreeUtil
import io.antarescircuit.jabbah.base.swing.UiUtil
import io.antarescircuit.jabbah.base.ui.UIBasics.PROP_TREE_SHOW_ROOT_HANDLES
import io.antarescircuit.jabbah.draw.graphics.Font
import io.antarescircuit.jabbah.draw.graphics.Graphics2DJvm
import io.antarescircuit.jabbah.draw.richtext.RichTextLabel
import io.antarescircuit.jabbah.edit.model.text.NamableTreeNode
import io.antarescircuit.jabbah.edit.model.text.description.NameChangedEvent
import io.antarescircuit.jabbah.execution.scheduler.SchedulerActivationStateEvent
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.ui.MetaGraphIconProvider
import io.antarescircuit.jabbah.graph.view.*
import io.antarescircuit.jabbah.graph.view.app.ScenarioAppService
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import java.awt.Component
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreeNode
import javax.swing.tree.TreeSelectionModel

/**
 * Displays the [Scenario] and [ScenarioStep] tree of a [GraphView].
 *
 * Draws custom icons for the [TreeNode]s that indicate the type of custom object associated with the [TreeNode].
 * Installs a [JPopupMenu] on every [TreeNode] that allows the user to add new objects, or to remove existing ones.
 * Supports moving [ScenarioStep]s within the same [Scenario] using drag & drop.
 */
class ScenarioTreeView(
	private val controller: ScenarioViewController,
	private val service: ScenarioAppService = GraphViewModule.scenarioAppService,
	private val eventBus: EventBus = BaseModule.eventBus
) : JTree() {

	companion object {
		private val LOG by logger(ScenarioTreeView::class)
	}

	/** The [JPopupMenu] to be displayed for the [GraphView] node.*/
	private val graphViewPopupMenu = JPopupMenu()

	/** The [JPopupMenu] to be displayed for a [Scenario] node.*/
	private val scenarioPopupMenu = JPopupMenu()

	/** The [JPopupMenu] to be displayed for a [ScenarioStep] node.*/
	private val scenarioStepPopupMenu = JPopupMenu()

	// Adds a [Scenario] to this [ScenarioTreeView]
	private val scenarioAddedHandler: EventHandler<ScenarioAddedEvent> = {
		if (it.graphView === this.graphView) {
			val scenarioNode = scenarioTreeModel.addScenario(it.scenario)
			selectionPath = JTreeUtil.getPath(scenarioNode)
		}
	}

	// Removes the [TreeNode] that represents a removed [Scenario]
	private val scenarioRemovedHandler: EventHandler<ScenarioRemovedEvent> = {
		if (it.graphView === this.graphView) {
			scenarioTreeModel.removeScenario(it.scenario)
		}
	}

	private val scenarioMovedHandler: EventHandler<ScenarioMovedEvent> = {
		if (it.graphView === this.graphView) {
			val stepNode = scenarioTreeModel.moveScenario(it.scenario, it.index)
			selectionPath = JTreeUtil.getPath(stepNode)
		}
	}

	// Adds an added [ScenarioStep] to this [ScenarioTreeView]
	private val scenarioStepAddedHandler: EventHandler<ScenarioStepAddedEvent> = {
		if (it.graphView === this.graphView) {
			val stepNode = scenarioTreeModel.addScenarioStep(it.scenario, it.scenarioStep)
			selectionPath = JTreeUtil.getPath(stepNode)
		}
	}

	// Removes the [TreeNode] that represents a removed [ScenarioStep]
	private val scenarioStepRemovedHandler: EventHandler<ScenarioStepRemovedEvent> = {
		if (it.graphView === this.graphView) {
			scenarioTreeModel.removeScenarioStep(it.scenario, it.scenarioStep)
		}
	}

	// Moves a [ScenarioStep] to another position within the same [Scenario]
	private val scenarioStepMovedHandler: EventHandler<ScenarioStepMovedEvent> = {
		if (it.graphView === this.graphView) {
			val stepNode = scenarioTreeModel.moveScenarioStep(it.scenario, it.scenarioStep, it.index)
			selectionPath = JTreeUtil.getPath(stepNode)
		}
	}

	// Disables this [ScenarioTreeView] when the [Scheduler] is active.
	private val activationStateHandler: EventHandler<SchedulerActivationStateEvent> = {
		if (it.scheduler === controller.applicationContextHolder.scheduler) {
			if (it.scheduler.isActive) {
				selectionModel.clearSelection()
			}
			isEnabled = !it.scheduler.isActive
		}
	}

	private val nameChangedHandler: EventHandler<NameChangedEvent> = {
		if (this.graphView == null) {
			// Nothing shown
		} else if (it.owner === this.graphView!!.graph) {
			scenarioTreeModel.updateGraphName()
		} else if (it.owner is Scenario) {
			scenarioTreeModel.updateScenarioName(it.owner as Scenario)
		} else if (it.owner is ScenarioStep) {
			scenarioTreeModel.updateScenarioStepName(it.owner as ScenarioStep)
		}
	}

	private val rightMouseAdapter = RightMouseListener()

	init {
		setShowsRootHandles(BaseModule.properties.getBoolean(PROP_TREE_SHOW_ROOT_HANDLES))
		selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
		addMouseListener(rightMouseAdapter)

		setCellRenderer(ScenarioTreeRenderer())
		setRowHeight(24)

		dragEnabled = true
		dropMode = DropMode.INSERT
		transferHandler = ScenarioDndTransferHandler()

		eventBus.register(ScenarioAddedEvent::class, scenarioAddedHandler)
		eventBus.register(ScenarioRemovedEvent::class, scenarioRemovedHandler)
		eventBus.register(ScenarioStepAddedEvent::class, scenarioStepAddedHandler)
		eventBus.register(ScenarioStepRemovedEvent::class, scenarioStepRemovedHandler)
		eventBus.register(ScenarioStepMovedEvent::class, scenarioStepMovedHandler)
		eventBus.register(SchedulerActivationStateEvent::class, activationStateHandler)
		eventBus.register(ScenarioMovedEvent::class, scenarioMovedHandler)
		eventBus.register(NameChangedEvent::class, nameChangedHandler)

		graphViewPopupMenu.add(ActionWrapperSwing(controller.addScenarioAction))
		scenarioPopupMenu.add(ActionWrapperSwing(controller.addScenarioStepAction))
		scenarioPopupMenu.add(ActionWrapperSwing(controller.deleteScenarioAction))
		scenarioStepPopupMenu.add(ActionWrapperSwing(controller.deleteScenarioStepAction))
	}

	fun dispose() {
		eventBus.unregister(scenarioAddedHandler)
		eventBus.unregister(scenarioRemovedHandler)
		eventBus.unregister(scenarioMovedHandler)
		eventBus.unregister(scenarioStepAddedHandler)
		eventBus.unregister(scenarioStepRemovedHandler)
		eventBus.unregister(scenarioStepMovedHandler)
		eventBus.unregister(activationStateHandler)
		eventBus.unregister(nameChangedHandler)
	}

	/** Holds the [GraphView] whose [Graph] is the source of the [Scenario] tree.*/
	var graphView: GraphView? = null
		set(value) {
			if (field != value) {
				field = value
				model = value?.let { ScenarioTreeModel(it, Graphics2DJvm.fromAwtFont(font)) } ?: DefaultTreeModel(null)
			}
		}

	/**
	 * Returns the currently selected [Scenario] or the [Scenario] of the currently selected
	 * [ScenarioStep].
	 */
	val selectedScenario: Scenario?
		get() {
			val path = selectionPath ?: return null
			val selectedObj = (path.lastPathComponent as DefaultMutableTreeNode).userObject
			if (selectedObj is Scenario) {
				return selectedObj
			} else if (selectedObj is ScenarioStep) {
				return (path.getPathComponent(path.pathCount - 2) as DefaultMutableTreeNode).userObject as Scenario
			}
			return null
		}

	/** Returns the currently selected [ScenarioStep], if any.*/
	val selectedScenarioStep: ScenarioStep?
		get() {
			val path = selectionPath ?: return null
			val selectedObj = (path.lastPathComponent as DefaultMutableTreeNode).userObject
			if (selectedObj is ScenarioStep) {
				return selectedObj
			}
			return null
		}

	/** Casts the generic model property to [ScenarioTreeModel]. */
	private val scenarioTreeModel: ScenarioTreeModel get() = model as ScenarioTreeModel

	private inner class RightMouseListener : MouseAdapter() {
		override fun mousePressed(e: MouseEvent?) {
			if (e?.button == MouseEvent.BUTTON3) {
				getPathForLocation(e.x, e.y)?.let { path ->
					requestFocusInWindow()
					selectionPath = path

					val menu = when ((path.lastPathComponent as DefaultMutableTreeNode).userObject) {
						is GraphView -> graphViewPopupMenu
						is Scenario -> scenarioPopupMenu
						is ScenarioStep -> scenarioStepPopupMenu
						else -> null
					}

					menu?.let {
						it.show(this@ScenarioTreeView, e.x, e.y)
					}
				}
			}
		}
	}

	private class ScenarioTransferable(val node: DefaultMutableTreeNode) : Transferable {

		companion object {
			val FLAVOR = DataFlavor("${DataFlavor.javaJVMLocalObjectMimeType};class=\"${String::class.java.name}\"")
		}

		override fun getTransferData(flavor: DataFlavor?): Any {
			if (flavor != FLAVOR) {
				throw UnsupportedFlavorException(flavor)
			}
			return node
		}

		override fun isDataFlavorSupported(flavor: DataFlavor?): Boolean = flavor == FLAVOR

		override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(FLAVOR)

	}

	/** Implements drag & drop behaviour for [ScenarioTreeView].*/
	private inner class ScenarioDndTransferHandler : TransferHandler() {

		override fun getSourceActions(c: JComponent?): Int = COPY

		override fun canImport(support: TransferSupport?): Boolean {
			if (support == null || !support.isDataFlavorSupported(ScenarioTransferable.FLAVOR)) {
				return false
			}
			if (!support.isDrop) {
				return false
			}

			val node = support.transferable.getTransferData(ScenarioTransferable.FLAVOR) as DefaultMutableTreeNode
			val dropLoc = support.dropLocation as JTree.DropLocation

			if (node.userObject is ScenarioStep) {
				// ScenarioStep can only be moved within its Scenario
				if (dropLoc.path == null || node.parent != dropLoc.path.lastPathComponent || dropLoc.childIndex < 0) {
					return false
				}
			} else if (node.userObject is Scenario) {
				// Scenario can only be moved within the first level
				if (dropLoc.path == null || dropLoc.path.pathCount > 1) {
					return false
				}
			}

			return true
		}

		override fun importData(support: TransferSupport?): Boolean {
			if (support == null || !support.isDataFlavorSupported(ScenarioTransferable.FLAVOR)) {
				return false
			}
			if (!support.isDrop) {
				return false
			}

			LOG.trace("importData")
			val node = support.transferable.getTransferData(ScenarioTransferable.FLAVOR) as DefaultMutableTreeNode
			val dropLoc = support.dropLocation as JTree.DropLocation

			if (node.userObject is ScenarioStep) {
				service.moveScenarioStep(
					controller.applicationDataHolder,
					((dropLoc.path.lastPathComponent as DefaultMutableTreeNode).userObject as Scenario).id,
					(node.userObject as ScenarioStep).id,
					dropLoc.childIndex
				)
			} else if (node.userObject is Scenario) {
				service.moveScenario(
					controller.applicationDataHolder,
					(node.userObject as Scenario).id,
					dropLoc.childIndex
				)
			} else {
				return false
			}


			return true
		}

		override fun createTransferable(c: JComponent?): Transferable? {
			val tree = c as JTree
			val treeNode = tree.selectionPath.lastPathComponent as DefaultMutableTreeNode

			return when (treeNode.userObject) {
				is ScenarioStep -> ScenarioTransferable(treeNode)
				is Scenario -> ScenarioTransferable(treeNode)
				else -> null
			}
		}
	}

	/** Extends [DefaultTreeModel] to add custom model manipulation methods. */
	private class ScenarioTreeModel(
		graphView: GraphView,
		font: Font
	) : DefaultTreeModel(NamableTreeNode(graphView, font)) {

		private val graphViewNode: DefaultMutableTreeNode get() = root as DefaultMutableTreeNode

		init {
			graphView.scenarios.getScenarios().forEach { addScenario(it) }
			nodeStructureChanged(root)
		}

		fun updateGraphName() {
			if (graphViewNode is NamableTreeNode) {
				(graphViewNode as NamableTreeNode).richTextName.reset()
			}
			nodeChanged(graphViewNode)
		}

		fun updateScenarioName(scenario: Scenario) {
			findScenarioNode(scenario)?.let { nodeChanged(it) }
		}

		fun updateScenarioStepName(scenarioStep: ScenarioStep) {
			findScenarioStepNode(scenarioStep)?.let { nodeChanged(it) }
		}

		fun addScenario(scenario: Scenario): TreeNode {
			val scenarioNode = DefaultMutableTreeNode(scenario)
			graphViewNode.add(scenarioNode)
			scenario.getScenarioSteps().forEach { addScenarioStep(it, scenarioNode) }
			nodesWereInserted(graphViewNode, intArrayOf(graphViewNode.childCount - 1))
			return scenarioNode
		}

		fun addScenarioStep(scenario: Scenario, step: ScenarioStep): TreeNode {
			return addScenarioStep(step, findScenarioNode(scenario)!!)
		}

		fun addScenarioStep(step: ScenarioStep, scenarioNode: DefaultMutableTreeNode): TreeNode {
			val newNode = DefaultMutableTreeNode(step)
			scenarioNode.add(newNode)
			nodesWereInserted(scenarioNode, intArrayOf(scenarioNode.childCount - 1))
			return newNode
		}

		fun removeScenario(scenario: Scenario) {
			val scenarioNode = findScenarioNode(scenario)
			val index = getScenarioIndex(scenario)
			if (index >= 0) {
				graphViewNode.remove(index)
				nodesWereRemoved(graphViewNode, intArrayOf(index), arrayOf(scenarioNode))
			}
		}

		fun removeScenarioStep(scenario: Scenario, scenarioStep: ScenarioStep) {
			val scenarioNode = findScenarioNode(scenario)
			val index = getScenarioStepIndex(scenarioNode!!, scenarioStep)
			if (index >= 0) {
				scenarioNode.remove(index)
				nodeStructureChanged(scenarioNode)
			}
		}

		fun moveScenarioStep(scenario: Scenario, scenarioStep: ScenarioStep, index: Int): TreeNode {
			val scenarioNode = findScenarioNode(scenario)
			val scenarioStepNode = findScenarioStepNode(scenarioStep)
			val oldIndex = getScenarioStepIndex(scenarioNode!!, scenarioStep)
			val effIndex = if (oldIndex <= index) index - 1 else index
			scenarioNode.remove(oldIndex)
			scenarioNode.insert(scenarioStepNode, effIndex)
			nodeStructureChanged(scenarioNode)
			return scenarioStepNode!!
		}

		fun moveScenario(scenario: Scenario, index: Int): TreeNode {
			val scenarioNode = findScenarioNode(scenario)
			val oldIndex = getScenarioIndex(scenario)
			val effIndex = if (oldIndex <= index) index - 1 else index
			(root as DefaultMutableTreeNode).remove(oldIndex)
			(root as DefaultMutableTreeNode).insert(scenarioNode, effIndex)
			nodeStructureChanged(root)
			return scenarioNode!!
		}

		private fun findScenarioNode(scenario: Scenario): DefaultMutableTreeNode? {
			for (e in graphViewNode.depthFirstEnumeration()) {
				if ((e as DefaultMutableTreeNode).userObject == scenario) {
					return e
				}
			}
			return null
		}

		private fun findScenarioStepNode(scenarioStep: ScenarioStep): DefaultMutableTreeNode? {
			for (e in graphViewNode.depthFirstEnumeration()) {
				if ((e as DefaultMutableTreeNode).userObject == scenarioStep) {
					return e
				}
			}
			return null
		}

		private fun getScenarioIndex(scenario: Scenario): Int {
			for (index in 0 until graphViewNode.childCount) {
				val item = (graphViewNode.getChildAt(index) as DefaultMutableTreeNode).userObject as Scenario
				if (item == scenario) {
					return index
				}
			}
			return -1
		}

		private fun getScenarioStepIndex(scenarioNode: DefaultMutableTreeNode, scenarioStep: ScenarioStep): Int {
			for (index in 0 until scenarioNode.childCount) {
				val item = (scenarioNode.getChildAt(index) as DefaultMutableTreeNode).userObject as ScenarioStep
				if (item == scenarioStep) {
					return index
				}
			}
			return -1
		}

	}

	/** Adds custom icons to the tree nodes.*/
	private class ScenarioTreeRenderer : RichTextLabel() {

		companion object {
			private val scenarioIcon = UiUtil.themedIcon("/img/scenario-20.png")
			private val stepIcon = UiUtil.themedIcon("/img/step-20.png")
		}

		override fun getTreeCellRendererComponent(tree: JTree?, value: Any?, sel: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean): Component {
			val component = super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus) as RichTextLabel
			component.richText = null

			when ((value as DefaultMutableTreeNode).userObject) {
				is Scenario -> {
					component.icon = scenarioIcon
					component.disabledIcon = scenarioIcon
				}
				is ScenarioStep -> {
					component.icon = stepIcon
					component.disabledIcon = stepIcon
				}
				is GraphView -> {
					val icon = (value.userObject as GraphView).graph?.let {
						MetaGraphIconProvider.provideIcon(it.type, false, StringUtils.isNotBlank(it.script))
					}
					component.richText = (value as NamableTreeNode).richTextName.value
					component.icon = icon
					component.disabledIcon = icon
				}
			}

			return component
		}
	}
}