package io.antarescircuit.jabbah.base.util

/**
 * Browser globals that exist in pages and in web workers alike. Use these instead of `kotlinx.browser.window`,
 * which doesn't exist in workers, where the web editor runs its engine.
 */
object JsGlobal {

	/** Whether the code runs without a DOM, i.e. in a web worker. */
	val isWorker: Boolean get() = jsIsWorker()

	fun dateNow(): Double = jsDateNow()

	fun performanceNow(): Double = jsPerformanceNow()

	fun randomUuid(): String? = jsRandomUuid()

	/**
	 * Handles exceptions thrown by timer callbacks and event listeners (see [guard]), which would otherwise be uncaught
	 * and, in a web worker, end it. `null` lets them propagate.
	 */
	var uncaughtErrorHandler: ((Throwable) -> Unit)? = null

	/** Runs [block], passing an exception to [uncaughtErrorHandler] if set. Use for callbacks from the browser. */
	inline fun guard(block: () -> Unit) {
		val handler = uncaughtErrorHandler
		if (handler == null) {
			block()
		} else {
			try {
				block()
			} catch (t: Throwable) {
				handler(t)
			}
		}
	}

	fun setTimeout(handler: () -> Unit, timeout: Int = 0): Int = jsSetTimeout({ guard(handler) }, timeout)

	fun clearTimeout(id: Int) = jsClearTimeout(id)

	fun setInterval(handler: () -> Unit, interval: Int): Int = jsSetInterval({ guard(handler) }, interval)

	fun clearInterval(id: Int) = jsClearInterval(id)

	/** Calls [handler] before the next frame; falls back to a timeout where workers lack animation frames. */
	fun requestAnimationFrame(handler: () -> Unit) = jsRequestAnimationFrame { guard(handler) }

	fun atob(data: String): String = jsAtob(data)

	fun decodeURIComponent(data: String): String = jsDecodeURIComponent(data)

	fun encodeURIComponent(data: String): String = jsEncodeURIComponent(data)

	fun fetchText(url: String, onSuccess: (String) -> Unit, onError: (String) -> Unit) =
		jsFetchText(url, onSuccess, onError)

	fun consoleLog(msg: String) = jsConsoleLog(msg)
	fun consoleInfo(msg: String) = jsConsoleInfo(msg)
	fun consoleWarn(msg: String) = jsConsoleWarn(msg)
	fun consoleError(msg: String) = jsConsoleError(msg)

	fun writeClipboard(text: String) = jsWriteClipboard(text)
}

internal expect fun jsIsWorker(): Boolean
internal expect fun jsDateNow(): Double
internal expect fun jsPerformanceNow(): Double
internal expect fun jsRandomUuid(): String?
internal expect fun jsSetTimeout(handler: () -> Unit, timeout: Int): Int
internal expect fun jsClearTimeout(id: Int)
internal expect fun jsSetInterval(handler: () -> Unit, interval: Int): Int
internal expect fun jsClearInterval(id: Int)
internal expect fun jsRequestAnimationFrame(handler: () -> Unit)
internal expect fun jsAtob(data: String): String
internal expect fun jsDecodeURIComponent(data: String): String
internal expect fun jsEncodeURIComponent(data: String): String
internal expect fun jsFetchText(url: String, onSuccess: (String) -> Unit, onError: (String) -> Unit)
internal expect fun jsConsoleLog(msg: String)
internal expect fun jsConsoleInfo(msg: String)
internal expect fun jsConsoleWarn(msg: String)
internal expect fun jsConsoleError(msg: String)
internal expect fun jsWriteClipboard(text: String)
