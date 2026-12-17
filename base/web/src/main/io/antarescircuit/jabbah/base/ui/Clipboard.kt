package io.antarescircuit.jabbah.base.ui

import io.antarescircuit.jabbah.base.util.JsGlobal

/**
 * Keeps clipboard contents in memory, because the browser clipboard can only be read asynchronously.
 * Contents are also written to the system clipboard (best effort), and web apps can feed system clipboard
 * contents from `paste` events into [setLocalContents] before pasting.
 *
 * Workers have no clipboard access: there, the web app sets `globalThis.antaresWriteClipboard` to a function
 * `(text) => void` that writes the system clipboard on the page.
 */
actual object Clipboard {

	private var contents: String? = null

	actual fun getStringContents(): String? = contents

	actual fun setStringContents(contents: String) {
		this.contents = contents
		JsGlobal.writeClipboard(contents)
	}

	/** Sets the contents without touching the system clipboard. */
	fun setLocalContents(contents: String) {
		this.contents = contents
	}
}
