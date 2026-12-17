package io.antarescircuit.jabbah.edit.command

import io.antarescircuit.jabbah.edit.Command

/**
 * Optionally notified after each [Command] of a [SourcingCommandManager] has been executed: when it is executed
 * first (or registered after it ran), redone, or replayed for undo. Lets an application keep state derived from the
 * history in step with it, e.g. whether a circuit's symbol has been edited by hand.
 */
object CommandExecutionObserver {
	var executed: ((Command) -> Unit)? = null
}
