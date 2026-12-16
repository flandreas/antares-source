package io.antarescircuit.jabbah.base

import io.antarescircuit.jabbah.base.LogLevel.*
import io.antarescircuit.jabbah.base.util.JsGlobal
import kotlin.reflect.KClass

/**
 * Implements [LogSystem] on web platforms (JS and WasmJs).
 */
actual object LogSystem {

	private val loggers = mutableMapOf<KClass<out Any>, Lazy<Logger>>()

	actual val PROP_LOG_LEVEL = "base.logLevel"

	actual var level: LogLevel = Warning

	actual fun getLogger(clazz: KClass<out Any>): Lazy<Logger> =
		loggers.getOrPut(clazz) { lazy { Logger() } }
}

actual class Logger(actual var level: LogLevel? = null) {

	actual fun userTrail(msg: String) {
		JsGlobal.consoleInfo(msg)
	}

	actual fun error(msg: String, t: Throwable?) {
		if (effectiveLevel().ordinal >= Error.ordinal) {
			JsGlobal.consoleError(if (t != null) "$msg: ${t.message}" else msg)
		}
	}

	actual fun warn(msg: String) {
		if (effectiveLevel().ordinal >= Warning.ordinal) {
			JsGlobal.consoleWarn(msg)
		}
	}

	actual fun info(msg: String) {
		if (effectiveLevel().ordinal >= Info.ordinal) {
			JsGlobal.consoleInfo(msg)
		}
	}

	actual fun debug(msg: String) {
		if (effectiveLevel().ordinal >= Debug.ordinal) {
			JsGlobal.consoleLog(msg)
		}
	}

	actual fun trace(msg: String) {
		if (effectiveLevel().ordinal >= Trace.ordinal) {
			JsGlobal.consoleLog(msg)
		}
	}

	actual fun isDebugEnabled(): Boolean = effectiveLevel().ordinal >= Debug.ordinal

	actual fun isTraceEnabled(): Boolean = effectiveLevel().ordinal >= Trace.ordinal

	private fun effectiveLevel(): LogLevel = level ?: LogSystem.level
}
