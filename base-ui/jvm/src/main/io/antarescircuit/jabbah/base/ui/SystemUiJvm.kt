package io.antarescircuit.jabbah.base.ui

import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.time.RealTimeTimerJvm
import java.awt.Frame
import javax.swing.JOptionPane
import javax.swing.SwingUtilities

/** Desktop adapters for the shared System API. */
object SystemUiJvm {

	fun install() {
		System.invoker = { SwingUtilities.invokeLater(it) }
		System.timerFactory = { RealTimeTimerJvm() }
		System.browser = BrowserLauncherJvm()::browse
		System.messageHandler = { title, message, isError ->
			JOptionPane.showMessageDialog(
				Frame.getFrames().firstOrNull(),
				message,
				title,
				if (isError) JOptionPane.ERROR_MESSAGE else JOptionPane.INFORMATION_MESSAGE,
			)
		}
	}
}
