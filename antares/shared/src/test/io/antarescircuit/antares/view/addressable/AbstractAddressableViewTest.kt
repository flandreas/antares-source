package io.antarescircuit.antares.view.addressable

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.addressable.ROM
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.time.ControlledTimeService
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.Font
import io.antarescircuit.jabbah.draw.graphics.Graphics2D
import io.antarescircuit.jabbah.draw.graphics.Stroke
import io.antarescircuit.jabbah.execution.scheduler.Scheduler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.execution.scheduler.SchedulerTask
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContext
import io.antarescircuit.jabbah.graph.app.ApplicationMode
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

class AbstractAddressableViewTest {

	@BeforeTest
	fun setup() {
		AntaresTestRule.configure()
	}

	@Test
	fun shouldScrollToAccessedAddressEvenIfDeselectedBeforePauseAtHighSpeed() {
		val eventBus = EventBusImpl()
		val speed = SystemSpeed(speed = SystemSpeed.MAX_SPEED, eventBus = eventBus)
		val speedCategory = CurrentSystemSpeedCategory(speed, eventBus)
		val timeService = ControlledTimeService()
		val noopTask = object : SchedulerTask {
			override val nameKey: String = "noop"
			override fun bind(scheduler: Scheduler) {}
			override fun startIfNeeded() {}
			override fun stop() {}
			override fun dispose() {}
		}
		val scheduler = SchedulerImpl(
			currentSystemSpeedCategory = speedCategory,
			task = noopTask,
			eventBus = eventBus,
			timeService = timeService
		)

		val rom = ROM().apply {
			addressWidth = BitWidth.BW_8
			dataWidth = BitWidth.BW_8
		}
		val romView = ROMView(eventBus = eventBus, model = rom).apply {
			showContents = true
		}

		try {
			scheduler.isActive = true
			assertTrue(scheduler.isStateHidden, "Max speed should run with isStateHidden = true")

			rom.executionInitialize(scheduler)
			rom.executionStart(scheduler)
			timeService.setTimeMillis(1_000L)
			scheduler.proceedTo(1_000_000_000L)

			// Select chip and access address 32 (0x20) at high speed
			rom.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), scheduler)
			rom.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(rom.addressWidth, 32UL), scheduler)
			timeService.setTimeMillis(2_000L)
			scheduler.proceedTo(2_000_000_000L)

			// Deselect chip while still at high speed, then pause
			rom.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(false), scheduler)
			timeService.setTimeMillis(3_000L)
			scheduler.proceedTo(3_000_000_000L)
			speed.pause()

			val drawnStrings = mutableListOf<String>()
			val g = object : Graphics2D by mock<Graphics2D>(MockMode.autofill) {
				override var color: Color = Color.BLACK
				override var stroke: Stroke = Stroke(1.0f)
				override var font: Font = romView.font
				override fun drawString(s: String, x: Int, y: Int) {
					drawnStrings.add(s)
				}
			}
			val appContext = GraphApplicationContext(
				systemSpeedCategory = speedCategory,
				mode = ApplicationMode.EXECUTE,
				isPausing = true
			)
			romView.draw(DrawContext(g, appContext = appContext))

			assertTrue(
				drawnStrings.contains("20"),
				"Visible rows should follow last selected address 0x20 even when deselected before pausing, but drew: $drawnStrings"
			)
		} finally {
			rom.executionStopped(scheduler)
			romView.dispose()
			scheduler.dispose()
		}
	}
}
