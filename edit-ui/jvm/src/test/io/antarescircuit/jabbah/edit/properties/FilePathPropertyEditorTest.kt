package io.antarescircuit.jabbah.edit.properties

import com.l2fprod.common.propertysheet.CellEditorAdapter
import io.antarescircuit.jabbah.base.Translations
import java.awt.Component
import java.io.File
import javax.swing.JButton
import javax.swing.JFileChooser
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.event.CellEditorListener
import javax.swing.event.ChangeEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FilePathPropertyEditorTest {

    @Test
    fun shouldCommitManuallyEnteredAndClearedPaths() = onEdt {
        val editor = FilePathPropertyEditor()
        val adapter = CellEditorAdapter(editor)
        val committed = mutableListOf<Any?>()
        adapter.addCellEditorListener(object : CellEditorListener {
            override fun editingStopped(e: ChangeEvent) {
                committed.add(adapter.cellEditorValue)
            }
            override fun editingCanceled(e: ChangeEvent) {}
        })
        adapter.getTableCellEditorComponent(JTable(), FilePath("old.txt"), true, 0, 0)

        textField(editor).text = "relative directory/memory dump.txt"
        textField(editor).postActionEvent()
        assertEquals(FilePath("relative directory/memory dump.txt"), committed.last())

        editor.setValue(committed.last())
        textField(editor).text = ""
        textField(editor).postActionEvent()
        assertNull(committed.last())
    }

    @Test
    fun shouldSelectAFileStartingAtTheEnteredPathAndNotifyThePropertySheet() = onEdt {
        val chosen = File("selected memory.txt").absoluteFile
        val entered = File("typed memory.txt").absoluteFile
        var shown = 0
        val chooser = object : JFileChooser() {
            override fun showOpenDialog(parent: Component?): Int {
                shown++
                assertEquals(entered, selectedFile)
                assertEquals(FILES_ONLY, fileSelectionMode)
                selectedFile = chosen
                return APPROVE_OPTION
            }
        }
        val editor = FilePathPropertyEditor { chooser }
        val changes = mutableListOf<Any?>()
        editor.addPropertyChangeListener { changes.add(it.newValue) }
        editor.value = FilePath("old.txt")
        textField(editor).text = entered.path

        button(editor).doClick()

        assertEquals(1, shown)
        assertEquals(FilePath(chosen.path), editor.value)
        assertEquals(listOf<Any?>(FilePath(chosen.path)), changes)
    }

    @Test
    fun shouldKeepTheEnteredPathWhenTheChooserIsCanceled() = onEdt {
        val chooser = object : JFileChooser() {
            override fun showOpenDialog(parent: Component?): Int {
                selectedFile = File("ignored.txt")
                return CANCEL_OPTION
            }
        }
        val editor = FilePathPropertyEditor { chooser }
        var changes = 0
        editor.addPropertyChangeListener { changes++ }
        editor.value = null
        assertEquals("", textField(editor).text)
        textField(editor).text = "manually entered.txt"

        button(editor).doClick()

        assertEquals(FilePath("manually entered.txt"), editor.value)
        assertEquals(0, changes)
    }

    private fun textField(editor: FilePathPropertyEditor): JTextField =
        (editor.customEditor as JPanel).components.filterIsInstance<JTextField>().single()

    private fun button(editor: FilePathPropertyEditor): JButton =
        (editor.customEditor as JPanel).components.filterIsInstance<JButton>().single()

    private fun onEdt(test: () -> Unit) {
        Translations.withAnyKey()
        SwingUtilities.invokeAndWait(test)
    }
}
