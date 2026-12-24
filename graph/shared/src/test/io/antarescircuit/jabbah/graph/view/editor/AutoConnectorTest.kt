package io.antarescircuit.jabbah.graph.view.editor

import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.editor.EditorImpl
import io.antarescircuit.jabbah.edit.view.DrawingViewImpl
import io.antarescircuit.jabbah.graph.view.GraphViewBuilder
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoConnectorTest {

    private val builder: GraphViewBuilder<Boolean>
    private val v1: TestVerticeView
    private val v2: TestVerticeView
    private val editor: Editor

    init {
        GraphViewTestRule.configure()
        builder = GraphViewBuilder()
        v1 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v1", 100, 100))
        v2 = builder.addVerticeView(TestVerticeView.createEastOutputVerticeView("v2", 200, 100))
        @Suppress("UNCHECKED_CAST")
        editor = EditorImpl(DrawingViewImpl(builder.build() as Drawing<Component>))
    }

    @AfterTest
    fun cleanUp() {
        AutoConnector.handleDragTerminated(editor)
    }

    @Test
    fun shouldAllowOutputToInput() {
        v1.moveBy(60.0, 0.0)

        AutoConnector.handleDragged(editor, v1)

        val highlight = editor.view.animationContainer.drawables.first() as AutoConnectorHighlight
        assertEquals(1, highlight.points.size)
    }

    @Test
    fun shouldAllowInputToOutput() {
        v2.moveBy(-60.0, 0.0)

        AutoConnector.handleDragged(editor, v2)

        val highlight = editor.view.animationContainer.drawables.first() as AutoConnectorHighlight
        assertEquals(1, highlight.points.size)
    }

    @Test
    fun shouldDenySameTypes() {
        v1.moveBy(100.0, 0.0)

        AutoConnector.handleDragged(editor, v1)

        val highlight = editor.view.animationContainer.drawables.first() as AutoConnectorHighlight
        assertEquals(2, highlight.denyPoints.size)
    }

    @Test
    fun shouldIgnoreHiddenInputAtOpenEdgeEndpoint() {
        val input = v2.model.getInput<Boolean>()
        builder.connectOutputOpen(v1, v2.getPortConnectionPoint(input))
        val portView = v2.getPortView(input)!!
        portView.visible = false
        assertNoMatch(v2)

        portView.visible = true
        AutoConnector.handleDragged(editor, v2)
        val highlight = editor.view.animationContainer.drawables.single() as AutoConnectorHighlight
        assertEquals(1, highlight.points.size)
        assertTrue(AutoConnector.handleDragFinished(editor, v2).isNotEmpty())
    }

    @Test
    fun shouldIgnoreHiddenPortOnEitherComponent() {
        v1.moveBy(60.0, 0.0)
        v2.getPortView(v2.model.getInput<Boolean>())!!.visible = false
        assertNoMatch(v1)
        assertNoMatch(v2)
    }

    private fun assertNoMatch(dragged: TestVerticeView) {
        AutoConnector.handleDragged(editor, dragged)
        assertTrue(editor.view.animationContainer.drawables.none { it is AutoConnectorHighlight })
        assertTrue(AutoConnector.handleDragFinished(editor, dragged).isEmpty())
    }
}
