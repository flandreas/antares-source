package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.swing.FileExtensionFilter
import io.antarescircuit.jabbah.base.swing.RememberingFileChooser
import io.antarescircuit.jabbah.edit.auth.Operation
import io.antarescircuit.jabbah.graph.MetaGraphBundle
import io.antarescircuit.jabbah.graph.ui.library.LibraryTreeViewController
import org.apache.commons.io.FilenameUtils
import java.awt.Frame
import javax.swing.JFileChooser
import javax.swing.JOptionPane

/**
 * Imports a [MetaGraphBundle] from a ZIP file.
 */
class ImportMetaGraphAction(
	controller: LibraryTreeViewController,
) : AbstractLibraryDirectoryAction(
	"library.action.importMetaGraph",
	Operation.Change,
	controller
) {

	companion object {
		private val LOG by logger(ImportMetaGraphAction::class)
	}

	override val opensDialog: Boolean get() = true

	override fun execute(event: ActionEvent) {
		val fileChooser = RememberingFileChooser(ExportMetaGraphAction.EXPORT_FILE_USAGE)
		fileChooser.dialogTitle = name
		fileChooser.fileFilter = createFilter()
		if (fileChooser.showOpenDialog(Frame.getFrames()[0]) == JFileChooser.APPROVE_OPTION) {
			import(fileChooser.selectedFile.absolutePath)
		}
	}

	private fun import(path: String) {
		val destination = selectedFolder
		val service = destination.library!!.libraryService
		val bundleName = FilenameUtils.getBaseName(path)
		var replaceIfUuidExists = false
		var copyIfSystemUuidExists = false
		do {
			var repeat = false
			LOG.userTrail("Import bundle '$bundleName', replace if UUID exists = $replaceIfUuidExists, copy system graphs = $copyIfSystemUuidExists")

			val result = service.importMetaGraphBundle(
				path, bundleName, destination, replaceIfUuidExists, LibraryModule.libraryHolder, copyIfSystemUuidExists,
			)
			when (result.type) {
				MetaGraphBundleImportResultType.Success -> handleSuccessfulImport()
				MetaGraphBundleImportResultType.Invalid -> handleInvalidImportFile(bundleName)
				MetaGraphBundleImportResultType.StaleLibraryReference -> handleStaleLibraryReference(bundleName)
				MetaGraphBundleImportResultType.UuidAlreadyExists -> {
					if (handleImportConflict("library.action.importMetaGraph.uuidAlreadyExists.msg") != true) {
						return
					}
					replaceIfUuidExists = true
					repeat = true
				}
				MetaGraphBundleImportResultType.SystemUuidAlreadyExists -> {
					if (handleImportConflict("library.action.importMetaGraph.systemUuidAlreadyExists.msg") != true) {
						return
					}
					copyIfSystemUuidExists = true
					repeat = true
				}
				MetaGraphBundleImportResultType.ApplicationTooOld -> handleApplicationTooOld(result.param!!)
			}

		} while (repeat)
	}

	private fun createFilter(): javax.swing.filechooser.FileFilter =
		FileExtensionFilter(ExportMetaGraphAction.EXPORT_FILE_EXTENSION, Translations.getString("library.action.importMetaGraph.filer.name"))

	private fun handleSuccessfulImport() {
		JOptionPane.showConfirmDialog(
			Frame.getFrames()[0],
			Translations.getString("library.action.importMetaGraph.success.msg"),
			name,
			JOptionPane.DEFAULT_OPTION,
			JOptionPane.INFORMATION_MESSAGE)
	}

	private fun handleInvalidImportFile(bundleName: String) {
		JOptionPane.showConfirmDialog(
			Frame.getFrames()[0],
			Translations.getString("library.action.importMetaGraph.invalid.msg", bundleName),
			name,
			JOptionPane.DEFAULT_OPTION,
			JOptionPane.ERROR_MESSAGE)
	}

	private fun handleStaleLibraryReference(bundleName: String) {
		JOptionPane.showConfirmDialog(
			Frame.getFrames()[0],
			Translations.getString("library.action.importMetaGraph.staleLibraryReference.msg", bundleName),
			name,
			JOptionPane.DEFAULT_OPTION,
			JOptionPane.ERROR_MESSAGE)
	}

	private fun handleImportConflict(messageKey: String): Boolean? {
		val result = JOptionPane.showConfirmDialog(
			Frame.getFrames()[0],
			Translations.getString(messageKey),
			name,
			JOptionPane.YES_NO_CANCEL_OPTION,
			JOptionPane.QUESTION_MESSAGE)

		return when (result) {
			JOptionPane.YES_OPTION -> true
			JOptionPane.NO_OPTION -> false
			else -> null
		}
	}

	private fun handleApplicationTooOld(msg: String) {
		JOptionPane.showConfirmDialog(
			Frame.getFrames()[0],
			msg,
			name,
			JOptionPane.DEFAULT_OPTION,
			JOptionPane.ERROR_MESSAGE)
	}
}
