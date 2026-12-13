package io.antarescircuit.jabbah.edit.properties

import com.l2fprod.common.beans.editor.AbstractPropertyEditor
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.swing.RememberingFileChooser
import io.antarescircuit.jabbah.base.swing.UiUtil
import java.awt.BorderLayout
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.io.File
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.JTextField
import javax.swing.UIManager
import javax.swing.filechooser.FileFilter

/** Edits a path directly or selects a file through an open dialog. */
class FilePathPropertyEditor(
    private val fileFilter: FileFilter? = null,
    private val fileChooserFactory: () -> JFileChooser = { RememberingFileChooser("property.filePath") },
) : AbstractPropertyEditor() {

    private val textField = JTextField()
    private var initialValue: FilePath? = null

    init {
        val panel = JPanel(BorderLayout())
        panel.background = UIManager.getColor("Table.background")
        panel.add(textField, BorderLayout.CENTER)

        val button = JButton()
        button.icon = UiUtil.themedIcon(TextPropertyEditor.ICON_PATH)
        button.border = BorderFactory.createEmptyBorder()
        button.toolTipText = Translations.getString("base.action.chooseFile.title")
        button.isFocusable = false
        button.addActionListener { selectFile() }
        panel.add(button, BorderLayout.EAST)

        panel.addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent?) {
                textField.requestFocusInWindow()
                textField.selectAll()
            }
        })
        textField.addActionListener { firePropertyChange(initialValue, value) }
        editor = panel
    }

    override fun getValue(): FilePath? =
        textField.text.takeUnless(String::isBlank)?.let(::FilePath)

    override fun setValue(value: Any?) {
        initialValue = value as FilePath?
        textField.text = initialValue?.path.orEmpty()
    }

    private fun selectFile() {
        val chooser = fileChooserFactory()
        chooser.dialogTitle = Translations.getString("base.action.chooseFile.title")
        chooser.fileSelectionMode = JFileChooser.FILES_ONLY
        chooser.isMultiSelectionEnabled = false
        fileFilter?.let { chooser.fileFilter = it }
        value?.let {
            val file = File(it.path).absoluteFile
            if (file.isDirectory) {
                chooser.currentDirectory = file
            } else {
                chooser.selectedFile = file
            }
        }
        if (chooser.showOpenDialog(JFrame.getFrames().firstOrNull()) == JFileChooser.APPROVE_OPTION) {
            textField.text = chooser.selectedFile.absolutePath
            firePropertyChange(initialValue, value)
        }
    }
}
