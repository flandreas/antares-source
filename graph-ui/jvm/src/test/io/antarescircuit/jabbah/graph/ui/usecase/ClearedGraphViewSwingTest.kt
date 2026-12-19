package io.antarescircuit.jabbah.graph.ui.usecase

import com.l2fprod.common.propertysheet.PropertyEditorRegistry
import com.l2fprod.common.propertysheet.PropertyRendererRegistry
import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.edit.properties.PropertySheetPanelFactoryImpl
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContextHolder
import io.antarescircuit.jabbah.graph.model.GenericGraphType
import io.antarescircuit.jabbah.graph.ui.MetaGraphIconProvider
import io.antarescircuit.jabbah.graph.ui.scenario.ScenarioViewController
import io.antarescircuit.jabbah.graph.ui.scenario.ScenarioViewSwing
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.GraphViewBuilder
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import io.antarescircuit.jabbah.graph.view.module.GraphViewModuleJvm
import java.awt.image.BufferedImage
import javax.swing.ImageIcon
import javax.swing.SwingUtilities
import kotlin.test.Test

/** Closing the shown circuit clears the use case and scenario views, see `GraphEditView.clearGraphView`. */
class ClearedGraphViewSwingTest {

	private val eventBus = EventBusImpl()
	private val systemSpeed = SystemSpeed(eventBus = eventBus)
	private val category = CurrentSystemSpeedCategory(systemSpeed, eventBus)

	@Test
	fun usecaseViewShouldAcceptNoGraphView() = onEdt {
		val usecases = UsecaseViewController(mock(MockMode.autofill), mock(MockMode.autofill), holder(), mock(MockMode.autofill), eventBus)
		UsecaseViewSwing(usecases, eventBus, sheetFactory())
		usecases.graphView = graphView()
		usecases.graphView = null
	}

	@Test
	fun scenarioViewShouldAcceptNoGraphView() = onEdt {
		val scenarios = ScenarioViewController(mock(MockMode.autofill), mock(MockMode.autofill), holder(), mock(MockMode.autofill), eventBus)
		ScenarioViewSwing(scenarios, eventBus, sheetFactory())
		scenarios.graphView = graphView()
		scenarios.graphView = null
	}

	private fun holder() = GraphApplicationContextHolder(SchedulerImpl(category), eventBus, systemSpeed, category)

	private fun sheetFactory() = PropertySheetPanelFactoryImpl(PropertyRendererRegistry(), PropertyEditorRegistry())

	private fun graphView(): GraphView = GraphViewBuilder<Boolean>().build()

	private fun onEdt(block: () -> Unit) {
		var error: Throwable? = null
		SwingUtilities.invokeAndWait {
			try {
				GraphViewTestRule.configure()
				GraphViewModuleJvm.require()
				// The tree's root shows the circuit's icon
				val icon = ImageIcon(BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB))
				listOf(false, true).forEach { MetaGraphIconProvider.register(GenericGraphType, false, it, icon) }
				block()
			} catch (t: Throwable) {
				error = t
			}
		}
		error?.let { throw it }
	}
}
