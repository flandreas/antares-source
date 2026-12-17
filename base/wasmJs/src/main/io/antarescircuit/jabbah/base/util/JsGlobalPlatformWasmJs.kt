package io.antarescircuit.jabbah.base.util

internal actual fun jsIsWorker(): Boolean = js("typeof document === 'undefined'")

internal actual fun jsDateNow(): Double = js("Date.now()")

internal actual fun jsPerformanceNow(): Double = js("performance.now()")

internal actual fun jsRandomUuid(): String? =
	js("(globalThis.crypto && globalThis.crypto.randomUUID) ? globalThis.crypto.randomUUID() : null")

internal actual fun jsSetTimeout(handler: () -> Unit, timeout: Int): Int =
	js("setTimeout(handler, timeout)")

internal actual fun jsClearTimeout(id: Int): Unit = js("clearTimeout(id)")

internal actual fun jsSetInterval(handler: () -> Unit, interval: Int): Int =
	js("setInterval(handler, interval)")

internal actual fun jsClearInterval(id: Int): Unit = js("clearInterval(id)")

internal actual fun jsRequestAnimationFrame(handler: () -> Unit): Unit =
	js("(typeof requestAnimationFrame === 'function') ? requestAnimationFrame(function() { handler(); }) : setTimeout(handler, 16)")

internal actual fun jsAtob(data: String): String = js("atob(data)")

internal actual fun jsDecodeURIComponent(data: String): String = js("decodeURIComponent(data)")

internal actual fun jsEncodeURIComponent(data: String): String = js("encodeURIComponent(data)")

internal actual fun jsFetchText(url: String, onSuccess: (String) -> Unit, onError: (String) -> Unit): Unit =
	js("fetch(url).then(function(r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.text(); }).then(function(t) { onSuccess(t); }, function(e) { onError(String(e)); })")

internal actual fun jsConsoleLog(msg: String): Unit = js("console.log(msg)")
internal actual fun jsConsoleInfo(msg: String): Unit = js("console.info(msg)")
internal actual fun jsConsoleWarn(msg: String): Unit = js("console.warn(msg)")
internal actual fun jsConsoleError(msg: String): Unit = js("console.error(msg)")

internal actual fun jsWriteClipboard(text: String): Unit =
    js("{ try { if (globalThis.antaresWriteClipboard) { globalThis.antaresWriteClipboard(text); } else if (typeof navigator !== 'undefined' && navigator.clipboard) { navigator.clipboard.writeText(text).catch(function() {}); } } catch (_) {} }")
