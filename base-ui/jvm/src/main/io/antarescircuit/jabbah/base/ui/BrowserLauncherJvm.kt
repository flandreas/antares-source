package io.antarescircuit.jabbah.base.ui

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.swing.UiUtil
import java.awt.Desktop
import java.awt.Frame
import java.io.IOException
import java.net.URI
import javax.swing.JOptionPane
import javax.swing.JScrollPane
import javax.swing.JTextArea

/** Opens external URLs and lets users copy the URL when their browser cannot be started. */
internal class BrowserLauncherJvm(
	private val isBrowseSupported: () -> Boolean = {
		Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)
	},
	private val launch: (URI) -> Unit = { Desktop.getDesktop().browse(it) },
	private val showError: (String, String) -> Unit = ::showBrowserError,
) {

	companion object {

		private val LOG by logger(BrowserLauncherJvm::class)

		private fun showBrowserError(url: String, actionName: String) {
			val urlText = JTextArea(url, 3, 60).apply {
				isEditable = false
				lineWrap = true
				caretPosition = 0
				selectAll()
				accessibleContext.accessibleName = "URL"
			}
			UiUtil.selectAllOnFocusGained(urlText)
			JOptionPane.showMessageDialog(
				Frame.getFrames().firstOrNull(),
				arrayOf(Translations.getString("base.browse.cannotOpen.msg"), JScrollPane(urlText)),
				actionName,
				JOptionPane.ERROR_MESSAGE,
			)
		}
	}

	fun browse(url: String, actionName: String) {
		if (!isBrowseSupported()) {
			LOG.warn("Opening a browser is not supported for URL '$url'")
			showError(url, actionName)
			return
		}

		try {
			launch(URI(url))
		} catch (e: IOException) {
			LOG.error("Could not open browser for URL '$url' in action '$actionName'", e)
			showError(url, actionName)
		}
	}
}
