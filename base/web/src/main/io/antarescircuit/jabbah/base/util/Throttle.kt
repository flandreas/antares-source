package io.antarescircuit.jabbah.base.util


/**
 * Throttles calls of [function] to not more than once in [interval].
 */
class Throttle(
    private val function: () -> Unit,
    private val interval: Int,
) {
    private var timer: Int? = null

    fun invokeFirst() {
        if (timer == null) {
            function.invoke()
            timer = JsGlobal.setTimeout({ timer = null }, interval)
        }
    }

    fun invokeLast() {
        if (timer == null) {
            timer = JsGlobal.setTimeout(
                {
                    function.invoke()
                    timer = null
                },
                interval)
        }
    }
}