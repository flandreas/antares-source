package io.antarescircuit.jabbah.execution.actor

import io.antarescircuit.jabbah.execution.scheduler.Scheduler

/**
 * Represents the state of an [Actor] at the beginning of an execution step in order to support stateless [Actor]s.
 *
 * An [Actor] should capture its current state before requesting scheduling. The [Scheduler] keeps the passed
 * [ActorData] while the requests waits to be scheduled. At the end of an execution step, the [Actor]
 * receives the [ActorData] back in the method [Actor.actingDone].
 */
interface ActorData {

    /** Returns the data as a textual representation that can be used for logging and tracing.*/
    fun dataToString(): String?

    /**
     * Returns `true` if a request with this data that hasn't acted yet can take [later] instead, or `false`
     * if the [Actor] must act upon both, e.g. because they describe changes of different inputs.
     */
    fun isReplaceableBy(later: ActorData): Boolean = true
}

class SimpleActorData(val data: String? = null) : ActorData {
    override fun dataToString(): String? = data
}