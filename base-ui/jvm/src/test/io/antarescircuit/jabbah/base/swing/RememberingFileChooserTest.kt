package io.antarescircuit.jabbah.base.swing

import io.antarescircuit.jabbah.base.Settings
import java.io.File
import java.nio.file.Files
import javax.swing.JFileChooser
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class RememberingFileChooserTest {

	private val settings = Settings()
	private val root: File = Files.createTempDirectory("rememberingFileChooser").toFile().canonicalFile

	@AfterTest
	fun tearDown() {
		root.deleteRecursively()
	}

	@Test
	fun shouldRememberDirectoryOfApprovedFile() {
		val directory = File(root, "circuits").apply { mkdirs() }
		val chooser = RememberingFileChooser("test", settings)
		chooser.selectedFile = File(directory, "adder.cir")

		chooser.approveSelection()

		assertEquals(directory.absolutePath, settings.getString(RememberingFileChooser.property("test"), ""))
	}

	@Test
	fun shouldStartInRememberedDirectory() {
		val directory = File(root, "circuits").apply { mkdirs() }
		settings.set(RememberingFileChooser.property("test"), directory.absolutePath)

		val chooser = RememberingFileChooser("test", settings)

		assertEquals(directory, chooser.currentDirectory.canonicalFile)
	}

	@Test
	fun shouldStartInNearestExistingAncestorOfDeletedDirectory() {
		settings.set(RememberingFileChooser.property("test"), File(root, "gone/deeper").absolutePath)

		val chooser = RememberingFileChooser("test", settings)

		assertEquals(root, chooser.currentDirectory.canonicalFile)
	}

	@Test
	fun shouldRememberSelectedDirectoryInDirectoryMode() {
		val directory = File(root, "export").apply { mkdirs() }
		val chooser = RememberingFileChooser("test", settings)
		chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
		chooser.selectedFile = directory

		chooser.approveSelection()

		assertEquals(directory.absolutePath, settings.getString(RememberingFileChooser.property("test"), ""))
	}

	@Test
	fun shouldKeepUsagesSeparate() {
		val directory = File(root, "svg").apply { mkdirs() }
		val chooser = RememberingFileChooser("svg", settings)
		chooser.selectedFile = File(directory, "drawing.svg")

		chooser.approveSelection()

		assertFalse(settings.containsKey(RememberingFileChooser.property("vcd")))
	}

	@Test
	fun shouldNotRememberCancelledSelection() {
		val chooser = RememberingFileChooser("test", settings)
		chooser.selectedFile = File(root, "adder.cir")

		chooser.cancelSelection()

		assertFalse(settings.containsKey(RememberingFileChooser.property("test")))
	}
}
