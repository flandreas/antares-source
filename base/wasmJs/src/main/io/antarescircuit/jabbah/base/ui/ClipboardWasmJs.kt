package io.antarescircuit.jabbah.base.ui

/**
 * Headless in-memory [Clipboard] implementation for WasmJs.
 */
actual object Clipboard {

	private var contents: String? = null

	actual fun getStringContents(): String? = contents

	actual fun setStringContents(contents: String) {
		this.contents = contents
	}
}
