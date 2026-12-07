package io.antarescircuit.antares.standardlibrary

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.view.input.SwitchView
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.draw.DrawableAdapter
import io.antarescircuit.jabbah.draw.DrawableEvent
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests which simulation events make a multiplexer, which draws its data path by a script, repaint. */
class MultiplexerViewRepaintTest : AbstractStandardLibraryBasedCircuitTest() {

	private lateinit var multiplexerView: SubGraphVerticeView<*>
	private lateinit var selectView: SwitchView

	override fun createCircuit(): GraphView {
		val builder = TestCircuitBuilder("test", styleProvider, eventBus)
		multiplexerView = builder.add(LibraryModule.libraryHolder
			.getContainerLibraryElement(UUID("ae0652c3-7ad1-4664-9758-c4d2050e76a5"))!!
			.getNewInstance()) as SubGraphVerticeView<*>
		selectView = builder.addVerticeView(SwitchView())
		builder.connect(selectView, multiplexerView, multiplexerView.model.getInput("S"))
		return builder.build()
	}

	@Test
	fun shouldNotRepaintOnSelectionChangesWhenNetStateIsHidden() {
		assertEquals(0, countMultiplexerInvalidationsWhenSelecting(speed = 100))
	}

	@Test
	fun shouldRepaintOnSelectionChangesWhenNetStateIsShown() {
		assertTrue(countMultiplexerInvalidationsWhenSelecting(speed = 50) > 0)
	}

	private fun countMultiplexerInvalidationsWhenSelecting(speed: Int): Int {
		scheduler.systemSpeedCategory.systemSpeed.speed = speed
		startSimulation()
		proceedUntilQueueIsEmpty()
		var invalidations = 0
		multiplexerView.addDrawableListener(object : DrawableAdapter() {
			override fun drawableInvalidated(event: DrawableEvent) {
				invalidations++
			}
		})
		selectView.model.toggle(scheduler)
		proceedUntilQueueIsEmpty()
		return invalidations
	}
}
