package io.antarescircuit.antares.view.flipflop

import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresJvmTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.jabbah.edit.Command
import io.antarescircuit.jabbah.edit.CommandManager
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.DrawingViewMockBuilder
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.Undoable
import io.antarescircuit.jabbah.edit.model.DrawingImpl
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JKFlipFlopViewBeanInfoTest {

    private val editor = mock<Editor>()
    private val drawing = DrawingImpl<Component>()
    private val view: JKFlipFlopView

    init {
        AntaresJvmTestRule.configure()
        view = JKFlipFlopView()
        drawing.add(view)
        every { editor.drawing } returns drawing
        every { editor.view } returns DrawingViewMockBuilder().build<Component, Drawing<Component>>()
    }

    @AfterTest
    fun tearDown() {
        view.dispose()
    }

    @Test
    fun shouldReadInputLogicProperties() {
        view.jLogic = Logic.NEGATIVE
        view.kLogic = Logic.POSITIVE
        val properties = JKFlipFlopViewBeanInfo().getProperties(view, editor).associateBy { it.name }

        for ((name, expected) in mapOf("JLogic" to Logic.NEGATIVE, "KLogic" to Logic.POSITIVE)) {
            val property = properties.getValue(name)
            property.readFromObject(view)
            assertEquals(expected, property.value, name)
        }
    }

    @Test
    fun shouldChangeAndUndoInputLogicProperties() {
        val captured = Capture.slot<Command>()
        val manager = mock<CommandManager>()
        every { editor.commandManager } returns manager
        every { manager.beginTransaction(capture(captured), false) } calls { captured.get().execute() }
        every { manager.commitTransaction() } returns Unit
        val properties = JKFlipFlopViewBeanInfo().getProperties(view, editor).associateBy { it.name }
        for (name in listOf("JLogic", "KLogic")) {
            val property = properties.getValue(name)
            property.value = Logic.NEGATIVE
            property.writeToObject(view)
            assertEquals(if (name == "JLogic") Logic.NEGATIVE else Logic.POSITIVE, view.model.jLogic)
            assertEquals(if (name == "KLogic") Logic.NEGATIVE else Logic.POSITIVE, view.model.kLogic)

            (captured.get() as Undoable).undo()
            assertEquals(Logic.POSITIVE, view.model.jLogic)
            assertEquals(Logic.POSITIVE, view.model.kLogic)
        }
    }
}
