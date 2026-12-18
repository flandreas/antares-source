package io.antarescircuit.jabbah.base

import io.antarescircuit.jabbah.base.geom.AffineTransform
import io.antarescircuit.jabbah.base.geom.AffineTransformImpl
import io.antarescircuit.jabbah.base.geom.Path
import io.antarescircuit.jabbah.base.geom.Path2DJs
import io.antarescircuit.jabbah.base.time.RealTimeTimerJs
import io.antarescircuit.jabbah.base.time.Timer
import io.antarescircuit.jabbah.base.util.JsGlobal
import kotlin.random.Random
import kotlin.reflect.KClass

internal expect fun platformIdentityHashCode(obj: Any): Int
internal expect fun <T : Any> platformInstantiate(clazz: KClass<T>): T

/**
 * Implements [System] on web platforms (both Kotlin/JS and Kotlin/WasmJs).
 */
actual object System {

	actual var invoker: (() -> Unit) -> Unit = { it.invoke() }

	actual fun beep() {}

	actual fun currentTimeMillis(): Long = JsGlobal.dateNow().toLong()

	actual fun createTimer(): Timer = RealTimeTimerJs()

	actual fun getClassName(clazz: KClass<*>): String = clazz.simpleName!!

	actual fun getClassName(obj: Any): String = obj::class.simpleName!!

	actual fun getClass(obj: Any): KClass<*> = obj::class

	actual fun identityHashCode(obj: Any): Int = platformIdentityHashCode(obj)

	actual fun commonSuperClass(classes: Collection<KClass<*>>): KClass<*>? = null

	actual fun <T : Any> instantiate(clazz: KClass<T>): T = platformInstantiate(clazz)

	actual fun createAffineTransform(): AffineTransform = AffineTransformImpl()

	actual fun createPath(): Path = Path2DJs()

	actual fun createUUID(uuid: String?): UUID = uuid?.let { UUID(it) } ?: UUID(randomUuidString())

	actual fun invokeLater(invocable: () -> Unit) {
		invoker.invoke(invocable)
	}

	actual fun getActionAcceleratorKey(baseName: String): String = "$baseName.accelerator"

	/** The language of translations and translatable texts; set by the page before the editor starts. */
	var language: Language = Language.English

	actual fun currentLanguage(): Language = language

	actual fun browse(url: String, actionName: String) {
		throw NotImplementedError("System.browse() not implemented")
	}

	actual fun printStackTrace() {}

	actual fun breakpoint(condition: () -> Boolean) {}

	actual fun getFileContents(path: String): String? = null

	actual fun showModalMessage(title: String, message: String, isError: Boolean) {}
}

/** Creates a random (version 4) UUID string, formatted like `java.util.UUID.randomUUID()`. */
private fun randomUuidString(): String {
	JsGlobal.randomUuid()?.let { return it }
	val bytes = IntArray(16) { Random.nextInt(256) }
	bytes[6] = (bytes[6] and 0x0f) or 0x40
	bytes[8] = (bytes[8] and 0x3f) or 0x80
	val hex = bytes.joinToString("") { it.toString(16).padStart(2, '0') }
	return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
}
