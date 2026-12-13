package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.edit.auth.Operation.Change
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.graph.ui.library.LibraryTreeViewController
import java.awt.Component
import javax.swing.JOptionPane
import javax.swing.SwingUtilities

/**
 * Asks the user for the name of the new [LibraryDirectory] and adds a new [LibraryDirectory] as a child of
 * the currently selected [LibraryDirectory].
 */
class AddLibraryFolderAction(
    controller: LibraryTreeViewController,
) : AbstractLibraryDirectoryAction(
    actionBaseName = "library.action.addFolder",
    operation = Change,
    controller,
) {
    init {
        updateEnabled()
    }

    override val opensDialog: Boolean get() = true

    override fun execute(event: ActionEvent) {
        val parent = SwingUtilities.getWindowAncestor(controller.view as Component)
        var folderName = TranslatableText()
        while (true) {
            folderName = LibraryFolderPropertiesPanel.showAsDialog(
                parent = parent,
                title = name,
                name = folderName,
                editable = true,
            ) ?: return
            if (folderName.allTranslations().asSequence().any { it.text.isNotBlank() }) {
                break
            }
            JOptionPane.showMessageDialog(
                parent,
                Translations.getString("edit.property.name.empty.error"),
                name,
                JOptionPane.ERROR_MESSAGE,
            )
        }
        val directory = controller.selectedItem as LibraryDirectory
        directory.library!!.libraryService.addFolder(directory.library!!, folderName, directory)
    }
}
