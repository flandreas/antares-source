package io.antarescircuit.jabbah.execution.actor

import io.antarescircuit.jabbah.base.LongValue
import io.antarescircuit.jabbah.base.LongValueImpl
import io.antarescircuit.jabbah.execution.ExecutionError
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import kotlin.concurrent.Volatile

open class ActorImpl(
    override val id: Int = 0,
    propagationDelay: Long = 0
) : Actor {

    /**
     * Holds `null` (0 listeners), a single [ActorListener] (common 1-listener fast path), or a promoted
     * [ActorSupport] (2+ listeners). Stored in one volatile reference so promotion is atomic for concurrent readers.
     */
    @Volatile
    private var listenersState: Any? = null
    @Volatile
    private var singleListenerPending: Boolean = false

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
        get() = when (val state = listenersState) {
            null -> false
            is ActorSupport -> state.hasListeners
            else -> true
        }

    override fun addActorListener(l: ActorListener) {
        when (val state = listenersState) {
            null -> {
                singleListenerPending = false
                listenersState = l
            }
            is ActorSupport -> state.addListener(l)
            else -> {
                val existing = state as ActorListener
                if (existing == l) return
                val newSupport = ActorSupport(this)
                newSupport.addListener(existing, singleListenerPending)
                newSupport.addListener(l)
                listenersState = newSupport
                singleListenerPending = false
            }
        }
    }

    override fun removeActorListener(l: ActorListener) {
        when (val state = listenersState) {
            null -> {}
            is ActorSupport -> state.removeListener(l)
            else -> {
                if (state == l) {
                    listenersState = null
                    singleListenerPending = false
                }
            }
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
        when (val state = listenersState) {
            is ActorSupport -> {
                state.actingVisualized(signalHandler, l, data)
                return
            }
            null -> {}
            else -> {
                val existing = state as ActorListener
                if (existing == l) {
                    singleListenerPending = false
                } else {
                    addActorListener(l)
                    (listenersState as ActorSupport).actingVisualized(signalHandler, l, data)
                    return
                }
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

    fun requestActingAfter(signalHandler: SignalHandler, delay: Long, data: ActorData) {
        _state = ActorState.Waiting
        when (val state = listenersState) {
            is ActorSupport -> state.requestActingAfter(signalHandler, delay, data)
            null -> {
                singleListenerPending = false
                if (signalHandler is SchedulerImpl) {
                    signalHandler.requestActingAfter(this, delay, data)
                } else {
                    signalHandler.requestActingAfter(this, delay, data)
                }
            }
            else -> {
                if (signalHandler is SchedulerImpl) {
                    signalHandler.requestActingAfter(this, delay, data)
                } else {
                    signalHandler.requestActingAfter(this, delay, data)
                }
                singleListenerPending = false
                val l = state as ActorListener
                if (!l.isPassive) {
                    l.actingRequested(this, signalHandler, data)
                }
            }
        }
    }

    fun notifyActed(signalHandler: SignalHandler, data: ActorData) {
        when (val state = listenersState) {
            is ActorSupport -> state.notifyActed(signalHandler, data)
            null -> {
                singleListenerPending = false
                if (signalHandler is SchedulerImpl) {
                    signalHandler.actingDone(this, data)
                } else {
                    signalHandler.actingDone(this, data)
                }
            }
            else -> {
                val l = state as ActorListener
                if (l.isPassive) {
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
}
