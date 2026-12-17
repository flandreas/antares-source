package io.antarescircuit.jabbah.execution.actor

import io.antarescircuit.jabbah.base.LongValue
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.execution.ExecutionError
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl

open class ActorImpl(
    override val id: Int = 0,
    propagationDelay: Long = 0
) : Actor {

    /** Fast inline slot for the common 0-or-1 listener case, avoiding lazy/ActorSupport/Map overhead on every step. */
    private var singleListener: ActorListener? = null
    private var singleListenerPending: Boolean = false

    /** Only allocated if more than one [ActorListener] is registered on this [Actor] simultaneously. */
    private var actorSupport: ActorSupport? = null

    protected var executionRunning: Boolean = false
        private set

    private var _state: ActorState = ActorState.NonExecuting

    /**
     * The first pending request of the [io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl] that runs this
     * [Actor], which finds it here faster than in a map. Owned by that scheduler; untyped to keep this class
     * independent of it.
     */
    internal var scheduledRequest: Any? = null

    /** ---- [Actor] interface */

    override var propagationDelay: LongValue = LongValueImpl(propagationDelay)
        set(value) {
            require(value.value >= 0) { "Propagation delay must be greater than 0" }
            field = value
        }

    override var executionError: ExecutionError? = null

    override val state: ActorState get() = _state

    override val isBreakpoint: Boolean
        get() = singleListener != null || actorSupport?.hasListeners == true

    override fun addActorListener(l: ActorListener) {
        val support = actorSupport
        if (support != null) {
            support.addListener(l)
            return
        }
        val existing = singleListener
        if (existing == null || existing == l) {
            singleListener = l
            return
        }
        val newSupport = ActorSupport(this)
        newSupport.addListener(existing, singleListenerPending)
        newSupport.addListener(l)
        singleListener = null
        singleListenerPending = false
        actorSupport = newSupport
    }

    override fun removeActorListener(l: ActorListener) {
        val support = actorSupport
        if (support != null) {
            support.removeListener(l)
        } else if (singleListener == l) {
            singleListener = null
            singleListenerPending = false
        }
    }

    override fun executionInitialize(signalHandler: SignalHandler) {
        executionRunning = true
    }

    override fun executionStart(signalHandler: SignalHandler) {
        _state = ActorState.Idle
        executionError = null
    }

    override fun act(signalHandler: SignalHandler, data: ActorData) {
        _state = ActorState.Acting
        notifyActed(signalHandler, data)
    }

    override fun actingVisualized(signalHandler: SignalHandler, l: ActorListener, data: ActorData?) {
        val support = actorSupport
        if (support != null) {
            support.actingVisualized(signalHandler, l, data)
            return
        }
        val existing = singleListener
        if (existing != null) {
            if (existing == l) {
                singleListenerPending = false
            } else {
                addActorListener(l)
                actorSupport!!.actingVisualized(signalHandler, l, data)
                return
            }
        }
        if (!singleListenerPending) {
            if (signalHandler is SchedulerImpl) {
                signalHandler.actingDone(this, data)
            } else {
                signalHandler.actingDone(this, data)
            }
        }
    }

    override fun actingDone(signalHandler: SignalHandler, data: ActorData?) {
        // Stay Waiting if acting was requested again meanwhile
        if (_state == ActorState.Acting) {
            _state = ActorState.Idle
        }
    }

    override fun executionStopped(signalHandler: SignalHandler) {
        executionError = null
        _state = ActorState.NonExecuting
        executionRunning = false
    }

    /** ---- [ActorImpl] */

    protected fun hasActiveActorListener(): Boolean {
        val support = actorSupport
        if (support != null) {
            return support.hasActiveListener
        }
        val l = singleListener
        return l != null && !l.isPassive
    }

    fun requestActingAfter(signalHandler: SignalHandler, delay: Long, data: ActorData) {
        _state = ActorState.Waiting
        if (signalHandler is SchedulerImpl) {
            signalHandler.requestActingAfter(this, delay, data)
        } else {
            signalHandler.requestActingAfter(this, delay, data)
        }
        val support = actorSupport
        if (support != null) {
            support.notifyActingRequested(signalHandler, data)
        } else {
            singleListenerPending = false
            val l = singleListener
            if (l != null && !l.isPassive) {
                l.actingRequested(this, signalHandler, data)
            }
        }
    }

    fun notifyActed(signalHandler: SignalHandler, data: ActorData) {
        val support = actorSupport
        if (support != null) {
            support.notifyActed(signalHandler, data)
        } else {
            val l = singleListener
            if (l == null || l.isPassive) {
                singleListenerPending = false
                if (signalHandler is SchedulerImpl) {
                    signalHandler.actingDone(this, data)
                } else {
                    signalHandler.actingDone(this, data)
                }
            } else {
                singleListenerPending = true
                l.acted(this, signalHandler, data)
            }
        }
    }
}