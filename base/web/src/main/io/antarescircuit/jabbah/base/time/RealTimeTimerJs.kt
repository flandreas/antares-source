package io.antarescircuit.jabbah.base.time

import io.antarescircuit.jabbah.base.util.JsGlobal

import io.antarescircuit.jabbah.base.event.ActionEvent

/**
 * Implements the [Timer] interface on the JavaScript platform.
 */
class RealTimeTimerJs : Timer {

    /** The ID returned from `window.setInterval()`.*/
    private var id: Int? = null

    /** Like the JVM timers, a changed interval takes effect immediately, also while running. */
    override var interval: Int = 0
        set(value) {
            if (value == field) return
            field = value
            if (id != null && value > 0) {
                stop()
                start()
            }
        }

    private var handler: ((ActionEvent) -> Unit)? = null

	private var repeats: Boolean = true

    /** ---- [Timer] interface */

    override fun initialize(interval: Int, repeats: Boolean, handler: (ActionEvent) -> Unit): Timer {
        if (this.interval > 0) {
            throw IllegalStateException("already initialized")
        }
        this.interval = interval
        this.handler = handler
	    this.repeats = repeats

	    return this
    }

    override fun start() {
        if (interval == 0) {
            throw IllegalStateException("not yet initialized")
        }
	    if (id != null) {
	    	// already running
	    	return
	    }
	    id = if (repeats) {
		    JsGlobal.setInterval({
			    handler!!(ActionEvent(null, this, 0, "timer", JsGlobal.dateNow().toLong()))
		    }, interval)
	    } else {
	    	JsGlobal.setTimeout({
			    // A one-shot timer has stopped once it fired, so that it can be started again (like the JVM timers)
			    id = null
			    handler!!(ActionEvent(null, this, 0, "timer", JsGlobal.dateNow().toLong()))
		    }, interval)
	    }
    }

    override fun stop() {
        if (interval == 0) {
            throw IllegalStateException("not yet initialized")
        }
	    id?.let {
	    	if (repeats) {
			    JsGlobal.clearInterval(it)
		    } else {
		        JsGlobal.clearTimeout(it)
		    }
		    id = null
	    }
    }

    override fun isRunning(): Boolean = id != null
}