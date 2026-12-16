package io.antarescircuit.jabbah.draw.ui

import io.antarescircuit.jabbah.animation.Animator
import io.antarescircuit.jabbah.base.util.JsGlobal

actual object Toast {
	actual fun show(message: String, animator: Animator) {
		JsGlobal.consoleLog("Toast not yet implemented")
	}
}
