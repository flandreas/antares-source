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
            var activeEntries: ArrayList<Entry>? = null
            for (i in 0 until list.size) {
                val entry = list[i]
                if (!entry.listener.isPassive) {
                    entry.isPending = true
                    if (activeEntries == null) activeEntries = ArrayList(list.size)
                    activeEntries.add(entry)
                } else {
                    entry.isPending = false
                }
            }
            if (activeEntries == null) {
                signalHandler.actingDone(actor, data)
                return
            }
            // Track remaining active listeners to notify in this wave so that an earlier listener calling
            // requestActingAfter()/actingVisualized() during acted() cannot drop later listeners or finish early.
            val count = activeEntries.size
            for (i in 0 until count) {
                activeEntries[i].pendingNotifyCount++
            }
            var nextIdx = 0
            try {
                while (nextIdx < count) {
                    val entry = activeEntries[nextIdx]
                    nextIdx++
                    entry.pendingNotifyCount--
                    entry.isPending = true
                    entry.listener.acted(actor, signalHandler, data)
                }
            } finally {
                while (nextIdx < count) {
                    activeEntries[nextIdx].pendingNotifyCount--
                    nextIdx++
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
            val entry = list[i]
            if (entry.isPending || entry.pendingNotifyCount > 0) return false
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
    private class Entry(val listener: ActorListener, var isPending: Boolean = false, var pendingNotifyCount: Int = 0)
}