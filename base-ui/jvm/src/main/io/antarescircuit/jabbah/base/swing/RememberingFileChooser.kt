package io.antarescircuit.jabbah.base.swing

import io.antarescircuit.jabbah.base.Settings
import io.antarescircuit.jabbah.base.module.BaseModule
import java.io.File
import javax.swing.JFileChooser

/**
 * A [JFileChooser] that opens in the directory last used for the same [usage],
 * and remembers the directory of an approved selection in the user's [Settings].
 *
 * If the remembered directory no longer exists, its nearest existing ancestor is used.
 * An absolute [selectedFile] set after construction still takes precedence,
 * because [JFileChooser] then switches to that file's directory.
 */
open class RememberingFileChooser(
	private val usage: String,
	private val settings: Settings = BaseModule.settings,
) : JFileChooser() {

	companion object {
		const val PROPERTY_PREFIX = "base.fileChooser.lastDirectory"

		fun property(usage: String): String = "$PROPERTY_PREFIX.$usage"
	}

	init {
		rememberedDirectory()?.let { currentDirectory = it }
	}

	override fun approveSelection() {
		rememberDirectory()
		super.approveSelection()
	}

	private fun rememberedDirectory(): File? =
		settings.getString(property(usage), "")
			.takeIf(String::isNotBlank)
			?.let { generateSequence(File(it)) { file -> file.parentFile }.firstOrNull(File::isDirectory) }

	private fun rememberDirectory() {
		val selected = selectedFile?.absoluteFile
		val directory = when {
			selected == null -> currentDirectory
			fileSelectionMode != FILES_ONLY && selected.isDirectory -> selected
			else -> selected.parentFile ?: currentDirectory
		}
		directory?.let { settings.set(property(usage), it.absolutePath) }
	}
}
