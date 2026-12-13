package io.antarescircuit.jabbah.graph.view.port

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.mock
import io.antarescircuit.jabbah.base.PROP_BEGINNER_HELP_TOOLTIP
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.time.Timer
import io.antarescircuit.jabbah.base.time.TimerHandler
import io.antarescircuit.jabbah.draw.drawable.ArrowBubble
import io.antarescircuit.jabbah.draw.view.TooltipHandler
import io.antarescircuit.jabbah.draw.view.TooltipManager
import io.antarescircuit.jabbah.edit.ToolTestUtil
import io.antarescircuit.jabbah.edit.select.SelectionToolImpl
import io.antarescircuit.jabbah.graph.view.AbstractGraphViewEditingTest
import io.antarescircuit.jabbah.graph.view.connect.ConnectMethod
import io.antarescircuit.jabbah.graph.view.connect.CurrentConnectMethod
import io.antarescircuit.jabbah.graph.view.connect.highlight.ConnectionPointHighlighter
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PortTooltipEditingTest : AbstractGraphViewEditingTest() {

    private val previousTimerFactory = System.timerFactory
    private val previousEventBus = TooltipManager.eventBus
    private val previousConnectMethod = CurrentConnectMethod.defaultMethod
    private val timer = mock<Timer>(MockMode.autofill)
    private val timerHandler = Capture.slot<TimerHandler>()
    private lateinit var tool: SelectionToolImpl
    private lateinit var toolUtil: ToolTestUtil

    override fun setupCircuit() {
        builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v1", 100, 100))
    }

    @BeforeTest
    fun before() {
        val eventBus = EventBusImpl()
        TooltipManager.eventBus = eventBus
        System.timerFactory = { timer }
        every { timer.initialize(any(), false, capture(timerHandler)) } returns timer
        BaseModule.properties.set(TooltipHandler.PROP_TOOLTIPS_ENABLED, true)
        BaseModule.properties.set(PROP_BEGINNER_HELP_TOOLTIP, false)
        CurrentConnectMethod.defaultMethod = ConnectMethod.AutoLayout
        tool = SelectionToolImpl(editor, editor.selectionTool.rubberBandHandler, eventBus)
        toolUtil = ToolTestUtil(tool, editor)
        tool.activate()
    }

    @AfterTest
    fun after() {
        tool.dispose()
        ConnectionPointHighlighter.removePortViewHighlight()
        TooltipManager.eventBus = previousEventBus
        System.timerFactory = previousTimerFactory
        CurrentConnectMethod.defaultMethod = previousConnectMethod
        editor.dispose()
        view.dispose()
    }

    @Test
    fun shouldShowTooltipWhileHoveringOverInputConnectionPoint() {
        assertTooltipAtConnectionPoint(90)
    }

    @Test
    fun shouldShowTooltipWhileHoveringOverOutputConnectionPoint() {
        assertTooltipAtConnectionPoint(130)
    }

    @Test
    fun shouldShowTooltipWhileHoveringOverInputExternalLine() {
        assertTooltipAtConnectionPoint(95)
    }

    @Test
    fun shouldShowTooltipWhileHoveringOverOutputExternalLine() {
        assertTooltipAtConnectionPoint(125)
    }

    @Test
    fun shouldCancelPendingTooltipWhenLeavingThePort() {
        toolUtil.moveMouseTo(90, 100)
        toolUtil.moveMouseTo(91, 100)
        toolUtil.moveMouseTo(10000, 10000)
        assertNull(builder.graphView.getDrawableAt(10000.0, 10000.0))

        fireTooltipTimer()

        assertTrue(view.overlayContainer.drawables.isEmpty())
    }

    @Test
    fun shouldCancelPendingTooltipWhenConnectingStarts() {
        toolUtil.moveMouseTo(90, 100)
        toolUtil.moveMouseTo(91, 100)
        toolUtil.pressMouseAt(90, 100)

        fireTooltipTimer()

        assertTrue(view.overlayContainer.drawables.isEmpty())
    }

    private fun assertTooltipAtConnectionPoint(x: Int) {
        toolUtil.moveMouseTo(x, 100)
        toolUtil.moveMouseTo(x + 1, 100)
        assertTrue(ConnectionPointHighlighter.hasPortViewHighlight)
        assertTrue(view.overlayContainer.drawables.isEmpty())

        fireTooltipTimer()

        val bubble = view.overlayContainer.drawables.single() as ArrowBubble
        val connectionPoint = ConnectionPointHighlighter.portViewHighlight!!.location
        assertEquals(view.modelToDevice(connectionPoint).x, bubble.position.location.x)
        assertTrue(ConnectionPointHighlighter.hasPortViewHighlight)
    }

    private fun fireTooltipTimer() {
        timerHandler.get().invoke(ActionEvent(null, timer, 0, "timer", 0))
    }
}
