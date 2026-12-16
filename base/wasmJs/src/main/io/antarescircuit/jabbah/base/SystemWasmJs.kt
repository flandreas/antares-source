@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package io.antarescircuit.jabbah.base

import io.antarescircuit.jabbah.base.geom.AffineTransform
import io.antarescircuit.jabbah.base.geom.AffineTransformImpl
import io.antarescircuit.jabbah.base.geom.Path
import io.antarescircuit.jabbah.base.geom.Path2DJs
import io.antarescircuit.jabbah.base.time.Timer
import io.antarescircuit.jabbah.base.time.TimerHandler
import kotlin.random.Random
import kotlin.reflect.KClass

private fun jsDateNow(): Double = js("Date.now()")

private class StubTimerWasmJs : Timer {
	override var interval: Int = 100
	private var running = false
	override fun initialize(interval: Int, repeats: Boolean, handler: TimerHandler): Timer {
		this.interval = interval
		return this
	}
	override fun start() { running = true }
	override fun stop() { running = false }
	override fun isRunning(): Boolean = running
}

/**
 * Implements [System] on Kotlin/Wasm (wasmJs) for headless simulation benchmarks.
 */
actual object System {

	actual var invoker: (() -> Unit) -> Unit = { it.invoke() }

	actual fun beep() {}

	actual fun currentTimeMillis(): Long = jsDateNow().toLong()

	actual fun createTimer(): Timer = StubTimerWasmJs()

	actual fun getClassName(clazz: KClass<*>): String = clazz.simpleName!!

	actual fun getClassName(obj: Any): String = obj::class.simpleName!!

	actual fun getClass(obj: Any): KClass<*> = obj::class

	private var nextIdentityHashCode = 1

	actual fun identityHashCode(obj: Any): Int {
		if (obj is HasIdentityHash) {
			var h = obj.cachedIdentityHash
			if (h == 0) {
				h = nextIdentityHashCode++
				obj.cachedIdentityHash = h
			}
			return h
		}
		return 0
	}

	actual fun commonSuperClass(classes: Collection<KClass<*>>): KClass<*>? = null

	actual fun <T : Any> instantiate(clazz: KClass<T>): T {
		throw UnsupportedOperationException(
			"Reflective System.instantiate(${clazz.simpleName}) is unavailable on Kotlin/Wasm; register a factory lambda instead."
		)
	}

	actual fun createAffineTransform(): AffineTransform = AffineTransformImpl()

	actual fun createPath(): Path = Path2DJs()

	actual fun createUUID(uuid: String?): UUID = uuid?.let { UUID(it) } ?: UUID(randomUuidString())

	actual fun invokeLater(invocable: () -> Unit) {
		invoker.invoke(invocable)
	}

	actual fun getActionAcceleratorKey(baseName: String): String = "$baseName.accelerator"

	actual fun currentLanguage(): Language = Language.English

	actual fun browse(url: String, actionName: String) {
		throw NotImplementedError("System.browse() not implemented")
	}

	actual fun printStackTrace() {}

	actual fun breakpoint(condition: () -> Boolean) {}

	actual fun getFileContents(path: String): String? = null

	actual fun showModalMessage(title: String, message: String, isError: Boolean) {}
}

private fun randomUuidString(): String {
	val bytes = IntArray(16) { Random.nextInt(256) }
	bytes[6] = (bytes[6] and 0x0f) or 0x40
	bytes[8] = (bytes[8] and 0x3f) or 0x80
	val hex = bytes.joinToString("") { it.toString(16).padStart(2, '0') }
	return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
}
