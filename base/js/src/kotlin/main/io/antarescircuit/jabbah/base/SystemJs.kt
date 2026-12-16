package io.antarescircuit.jabbah.base

import kotlin.reflect.KClass

/**
 * Supports creating new instances of a [JsClass].
 * @see https://discuss.kotlinlang.org/t/creating-new-object-using-jsclass/2092
 */
fun <T : Any> JsClass<T>.newInstance(): T {
	inline fun callCtor(@Suppress("UNUSED_PARAMETER") ctor: dynamic) = js("new ctor()")
	return callCtor(asDynamic())
}

private var nextIdentityHashCode = 0

internal actual fun platformIdentityHashCode(obj: Any): Int {
	val d = obj.asDynamic()
	if (d.__jabbahIdentityHashCode == undefined) {
		d.__jabbahIdentityHashCode = nextIdentityHashCode++
	}
	return d.__jabbahIdentityHashCode as Int
}

internal actual fun <T : Any> platformInstantiate(clazz: KClass<T>): T = clazz.js.newInstance()
