package io.antarescircuit.jabbah.base.util

/**
 * Browser globals that exist in pages and in web workers alike. Use these instead of `kotlinx.browser.window`,
 * which doesn't exist in workers, where the web editor runs its engine.
 */
object JsGlobal {

	/** Whether the code runs without a DOM, i.e. in a web worker. */
	val isWorker: Boolean = js("typeof document === 'undefined'") as Boolean

	fun setTimeout(handler: () -> Unit, timeout: Int = 0): Int = js("setTimeout")(handler, timeout) as Int

	fun clearTimeout(id: Int) {
		js("clearTimeout")(id)
	}

	fun setInterval(handler: () -> Unit, interval: Int): Int = js("setInterval")(handler, interval) as Int

	fun clearInterval(id: Int) {
		js("clearInterval")(id)
	}

	private val hasAnimationFrames: Boolean = js("typeof requestAnimationFrame === 'function'") as Boolean

	/** Calls [handler] before the next frame; falls back to a timeout where workers lack animation frames. */
	fun requestAnimationFrame(handler: () -> Unit) {
		if (hasAnimationFrames) js("requestAnimationFrame")({ _: Double -> handler() }) else setTimeout(handler, 16)
	}

	fun atob(data: String): String = js("atob")(data) as String

	fun fetch(url: String, init: dynamic = undefined): dynamic = js("fetch")(url, init)
}
