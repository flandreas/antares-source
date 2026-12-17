package io.antarescircuit.jabbah.base.event

import io.antarescircuit.jabbah.base.JsExportable

@JsExportable
class ActionEvent(
	override val event: Any?,
	override val source: Any,
	override val modifiers: Int,
	val action: String,
	val time: Long
) : InputEvent {

	override fun consumeEvent() {
		// empty
	}

	override fun isEventConsumed(): Boolean = false
}

@JsExportable
interface ActionListener {
	fun actionPerformed(event: ActionEvent)
}
