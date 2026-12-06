package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.base.AbstractAction
import io.antarescircuit.jabbah.base.Action
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.event.ActionEvent
import io.antarescircuit.jabbah.base.io.WriteFileWrapper
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.richtext.RichText
import io.antarescircuit.jabbah.base.swing.RememberingFileChooser
import io.antarescircuit.jabbah.edit.auth.EditAuthModule
import io.antarescircuit.jabbah.edit.auth.User
import io.antarescircuit.jabbah.edit.auth.UserHolder
import io.antarescircuit.jabbah.graph.library.dictionary.LibraryDictionaryEntry
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.filechooser.FileNameExtensionFilter

abstract class AbstractLibraryPersistencePanel(
	private val managementService: AbstractLibraryManagementService,
	private val userHolder: UserHolder<User> = EditAuthModule.userHolder,
	isOpen: (entry: LibraryDictionaryEntry) -> Boolean,
	private val logName: String,
) : AbstractLibrarySelectionPanel(userHolder, isOpen) {

	companion object {
		private val LOG by logger(AbstractLibraryPersistencePanel::class)
	}

	protected val exportAction: Action = ExportAction()

	protected val importAction: Action = ImportAction()

	/** Manages various import situations by displaying UI to the user. */
	protected abstract val importProcess: AbstractLibraryImportProcess

	protected abstract val fileExtension: String
	protected abstract val fileTypeName: String
	protected abstract val exportActionNameKey: String
	protected abstract val importActionNameKey: String
	protected abstract val fileExtensionFilterName: String
	protected abstract fun getExportSuccessMsg(entry: LibraryDictionaryEntry): String

	private val fileChooserUsage: String get() = "graph.library.$fileExtension"

	private fun createFileNameFilter() = FileNameExtensionFilter("$fileTypeName (.$fileExtension)", fileExtension)

	/** Executed after successful import. */
	protected fun successHandler(library: Library, @Suppress("UNUSED_PARAMETER") process: AbstractLibraryImportProcess) {
		load()
		selectLibrary(library.uuid)
	}

	protected fun getLibraryIdentity(uuid: UUID): LibraryIdentification =
		LibraryIdentification(uuid, userHolder.user.identity)

	private inner class ExportAction : AbstractAction(exportActionNameKey) {
		override fun execute(event: ActionEvent) {
			selectedLibrary?.let {
				val fileChooser = RememberingFileChooser(fileChooserUsage)
				fileChooser.dialogTitle = name
				fileChooser.selectedFile = File("${RichText.stripToPlainText(it.name.value).replace("?", "")}.${fileExtension}")
				fileChooser.fileFilter = createFileNameFilter()

				if (fileChooser.showSaveDialog(this@AbstractLibraryPersistencePanel) == JFileChooser.APPROVE_OPTION) {
					LOG.userTrail("Export $logName ${it.uuid}")

					WriteFileWrapper.wrap(name) {
						managementService.export(getLibraryIdentity(it.uuid), fileChooser.selectedFile.absolutePath)
						JOptionPane.showConfirmDialog(
							this@AbstractLibraryPersistencePanel,
							getExportSuccessMsg(it),
							name,
							JOptionPane.DEFAULT_OPTION,
							JOptionPane.INFORMATION_MESSAGE
						)
					}
				}
			}
		}
	}

	private inner class ImportAction : AbstractAction(importActionNameKey) {

		override fun execute(event: ActionEvent) {
			val fileChooser = RememberingFileChooser(fileChooserUsage)
			fileChooser.dialogTitle = name
			fileChooser.fileFilter = createFileNameFilter()
			if (fileChooser.showOpenDialog(this@AbstractLibraryPersistencePanel) == JFileChooser.APPROVE_OPTION) {
				runBlocking {
					importProcess.import(fileChooser.selectedFile.absolutePath)
				}
			}
		}
	}
}