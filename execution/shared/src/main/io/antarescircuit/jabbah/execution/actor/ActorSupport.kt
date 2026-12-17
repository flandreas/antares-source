package io.antarescircuit.jabbah.execution.actor

import io.antarescircuit.jabbah.execution.SignalHandler

/**
 * Manages the interaction of an [Actor] with its [ActorListener]s and the [SignalHandler].
 */
class ActorSupport(private val actor: Actor) {

    /**
     * Holds registered [ActorListener]s in a small list instead of a map to avoid iterator and entry-set allocations.
     */
    private var entries: ArrayList<Entry>? = null

    val hasListeners: Boolean
        get() = entries != null && entries!!.isNotEmpty()

    val hasActiveListener: Boolean
        get() {
            val list = entries ?: return false
            for (i in 0 until list.size) {
                if (!list[i].listener.isPassive) return true
            }
            return false
        }

    fun addListener(l: ActorListener) {
        ensureEntry(l)
    }

    internal fun addListener(l: ActorListener, isPending: Boolean) {
        ensureEntry(l).isPending = isPending
    }

    fun removeListener(l: ActorListener) {
        val list = entries ?: return
        for (i in 0 until list.size) {
            if (list[i].listener == l) {
                list.removeAt(i)
                return
            }
        }
    }

    fun requestActingAfter(signalHandler: SignalHandler, delay: Long, data: ActorData) {
        signalHandler.requestActingAfter(actor, delay, data)
        notifyActingRequested(signalHandler, data)
    }

    fun notifyActed(signalHandler: SignalHandler, data: ActorData) {
        val list = entries
        if (list != null && list.isNotEmpty()) {
            var anyActive = false
            for (i in 0 until list.size) {
                val entry = list[i]
                if (!entry.listener.isPassive) {
                    anyActive = true
                    entry.isPending = true
                } else {
                    entry.isPending = false
                }
            }
            if (!anyActive) {
                signalHandler.actingDone(actor, data)
                return
            }
            for (i in 0 until list.size) {
                val entry = list[i]
                if (entry.isPending) {
                    entry.listener.acted(actor, signalHandler, data)
                }
            }
        } else {
            signalHandler.actingDone(actor, data)
        }
    }

    fun actingVisualized(signalHandler: SignalHandler, l: ActorListener, data: ActorData?) {
        if (entries != null) {
            ensureEntry(l).isPending = false
        }
        if (allDone()) {
            signalHandler.actingDone(actor, data)
        }
    }

    private fun ensureEntry(l: ActorListener): Entry {
        val list = entries ?: ArrayList<Entry>(2).also { entries = it }
        for (i in 0 until list.size) {
            val entry = list[i]
            if (entry.listener == l) return entry
        }
        return Entry(l).also { list.add(it) }
    }

    private fun allDone(): Boolean {
        val list = entries ?: return true
        for (i in 0 until list.size) {
            if (list[i].isPending) return false
        }
        return true
    }

    internal fun notifyActingRequested(signalHandler: SignalHandler, data: ActorData) {
        val list = entries ?: return
        for (i in 0 until list.size) {
            val entry = list[i]
            entry.isPending = false
            if (!entry.listener.isPassive) {
                entry.listener.actingRequested(actor, signalHandler, data)
            }
        }
    }

    /** Holds a registered [ActorListener] along with the information whether it is currently pending.*/
    private class Entry(val listener: ActorListener, var isPending: Boolean = false)
}