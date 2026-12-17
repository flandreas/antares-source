package io.antarescircuit.jabbah.base.util

private val _isWorker: Boolean = js("typeof document === 'undefined'") as Boolean
private val _hasRaf: Boolean = js("typeof requestAnimationFrame === 'function'") as Boolean

internal actual fun jsIsWorker(): Boolean = _isWorker

internal actual fun jsDateNow(): Double = kotlin.js.Date.now()

internal actual fun jsPerformanceNow(): Double = js("performance.now()") as Double

internal actual fun jsRandomUuid(): String? {
	val crypto = js("globalThis.crypto")
	return if (crypto != null && crypto.randomUUID != null) crypto.randomUUID() as String else null
}

internal actual fun jsSetTimeout(handler: () -> Unit, timeout: Int): Int = js("setTimeout")(handler, timeout) as Int

internal actual fun jsClearTimeout(id: Int) {
	js("clearTimeout")(id)
}

internal actual fun jsSetInterval(handler: () -> Unit, interval: Int): Int = js("setInterval")(handler, interval) as Int

internal actual fun jsClearInterval(id: Int) {
	js("clearInterval")(id)
}

internal actual fun jsRequestAnimationFrame(handler: () -> Unit) {
	if (_hasRaf) js("requestAnimationFrame")({ _: Double -> handler() }) else jsSetTimeout(handler, 16)
}

internal actual fun jsAtob(data: String): String = js("atob")(data) as String

internal actual fun jsDecodeURIComponent(data: String): String = js("decodeURIComponent")(data) as String

internal actual fun jsEncodeURIComponent(data: String): String = js("encodeURIComponent")(data) as String

internal actual fun jsFetchText(url: String, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
	// Only fetch failures reach [onError]; failures in [onSuccess] must not report the request a second time
	js("fetch")(url)
		.then { resp: dynamic -> if (resp.ok as Boolean) resp.text() else throw Error("HTTP ${resp.status}") }
		.then({ text: dynamic -> onSuccess(text as String) }, { err: dynamic -> onError(err.toString() as String) })
}

internal actual fun jsConsoleLog(msg: String) = console.log(msg)
internal actual fun jsConsoleInfo(msg: String) = console.info(msg)
internal actual fun jsConsoleWarn(msg: String) = console.warn(msg)
internal actual fun jsConsoleError(msg: String) = console.error(msg)

internal actual fun jsWriteClipboard(text: String) {
	try {
		val writer = js("globalThis.antaresWriteClipboard")
		if (writer != undefined && writer != null) {
			writer(text)
		} else {
			js("navigator").clipboard?.writeText(text)?.catch { _: dynamic -> }
		}
	} catch (_: Throwable) {
		// Clipboard API unavailable, e.g. insecure context
	}
}
