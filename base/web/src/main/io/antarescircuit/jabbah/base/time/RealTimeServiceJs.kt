package io.antarescircuit.jabbah.base.time

import io.antarescircuit.jabbah.base.util.JsGlobal

class RealTimeServiceJs : TimeService {

	override fun nowMillis(): Long = JsGlobal.dateNow().toLong()

	override fun nowNanos(): Long = 1_000_000 * nowMillis()
}
