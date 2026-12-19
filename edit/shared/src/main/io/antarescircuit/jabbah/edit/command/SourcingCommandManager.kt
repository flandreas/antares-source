package io.antarescircuit.jabbah.edit.command

import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.collection.Stack
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.*
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StorableCloner

/**
 * A [CommandManager] implementation that uses "command sourcing".
 *
 * Simple [Command]s implement [Undoable], which allows this [SourcingCommandManager] to simpy call
 * [Undoable.undo] when the [Command] has to be undone.
 *
 * In addition to relying on "undo" logic in [Command], [SourcingCommandManager] stores snapshots of the
 * [Storable] application data. When a [Command] has to be undone that doesn't implement [Undoable],
 * [SourcingCommandManager] takes the most recent [Snapshot] and replays all [Command]s registered since then,
 * except the one to be undone.
 *
 * When the application resets it undoable state, it is required to communicate this to this [SourcingCommandManager]
 * by calling [SourcingCommandManager.reset], which will then clean its undo and redo stacks and create a new
 * snapshot.
 *
 * When this [SourcingCommandManager] creates a new [Snapshot], it is set on [UndoableDataHolder]
 * as the new current undoable state.
 *
 * Note that it is not sufficient to create new [Snapshot]s in [execute], because clients can change the application
 * state during complex editing operations, and [register] a corresponding [Command] afterward.
 *
 * To bound memory usage, at most [PROP_MAX_SNAPSHOT_COUNT] [Snapshot]s are kept. When a new [Snapshot] exceeds
 * this limit, the oldest [Snapshot] is discarded together with its [Command]s, which can then no longer be undone.
 */
class SourcingCommandManager(
	override val eventBus: EventBus = BaseModule.eventBus,
	private val properties: Properties = BaseModule.properties
) : CommandManager {

	companion object {
		private val LOG by logger(SourcingCommandManager::class)
		const val PROP_MAX_COMMAND_COUNT_PER_SNAPSHOT = "edit.commandManager.cmdPerSnapshot"
		const val PROP_MAX_SNAPSHOT_COUNT = "edit.commandManager.maxSnapshots"
		private const val DEFAULT_STATE_NAME = "default"
	}

	private val maxCommandCountPerSnapshot: Int get() = properties.getInt(PROP_MAX_COMMAND_COUNT_PER_SNAPSHOT)

	private val maxSnapshotCount: Int get() = properties.getInt(PROP_MAX_SNAPSHOT_COUNT).coerceAtLeast(1)

	private val maxSnapshotSizeReached: Boolean get() =
		!state.snapshots.empty && state.snapshots.peek().undoCommandCount >= maxCommandCountPerSnapshot

	private val states = Stack<State>()
	private val state: State get() = states.peek()

	val snapshotCount: Int get() = state.snapshotCount
	val redoSnapshotCount: Int get() = state.redoSnapshotCount

	/** ---- [Iterable] interface */

	override fun iterator(): Iterator<Command> = CommandIterator()

	private inner class CommandIterator : AbstractIterator<Command>() {
		private val snapshotIterator = state.snapshots.items.iterator()
		private var transactionsIterator: Iterator<Transaction>? = if (snapshotIterator.hasNext()) {
			snapshotIterator.next().undoStack.items.iterator()
		} else {
			null
		}
		private var commandsIterator: Iterator<Command>? = if (transactionsIterator?.hasNext() == true) {
			transactionsIterator!!.next().commands.iterator()
		} else {
			null
		}

		override fun computeNext() {
			if (nextFromCommandIterator()) {
				return
			}
			if (nextFromTransactionIterator()) {
				return
			}
			if (nextFromSnapshotIterator()) {
				return
			}
			done()
		}

		private fun nextFromCommandIterator(): Boolean {
			if (commandsIterator?.hasNext() == true) {
				setNext(commandsIterator!!.next())
				return true
			}
			return false
		}

		private fun nextFromTransactionIterator(): Boolean {
			if (transactionsIterator?.hasNext() == true) {
				commandsIterator = transactionsIterator!!.next().commands.iterator()
				if (nextFromCommandIterator()) {
					return true
				}
			}
			return false
		}

		private fun nextFromSnapshotIterator(): Boolean {
			if (snapshotIterator.hasNext()) {
				transactionsIterator = snapshotIterator.next().undoStack.items.iterator()
				if (nextFromTransactionIterator()) {
					return true
				}
			}
			return false
		}
	}

	/** ---- [CommandManager] interface */

	override var active: Boolean = true
		set(value) {
			if (value != field) {
				field = value
				eventBus.post(CommandManagerActiveEvent(this))
			}
		}

	override val commandCount: Int get() = state.commandCount

	override val isInTransaction: Boolean get() = state.transaction != null

	override fun bindDataHolder(dataHolder: UndoableDataHolder) {
		LOG.trace("Binding to $dataHolder")
		states.push(State(DEFAULT_STATE_NAME, dataHolder))
		reset()
	}

	override fun canUndo(): Boolean {
		return state.transactionLevel == 0 && !state.snapshots.empty && state.snapshots.peek().canUndo
	}

	override fun hasChanges(): Boolean = canUndo() || state.historyDiscarded

	/** `true` if the oldest commands were dropped from the history, which then no longer reaches back to the start. */
	val isHistoryDiscarded: Boolean get() = state.historyDiscarded

	override fun canRedo(): Boolean {
		return state.transactionLevel == 0 && !state.snapshots.empty && state.snapshots.peek().canRedo || !state.redoSnapshots.empty
	}

	override fun reset() {
		LOG.trace("reset, creating snapshot")
		resetUndo()
		resetRedo()
		if (state.dataHolder.getUndoableState() != null) {
			addableSnapshot()
		}
		eventBus.post(CommandEvent(this, CommandEventType.RESET))
	}

	override fun register(command: Command) {
		LOG.trace("Register command '${command.getDescription()}'")
		resetRedo()
		if (state.transaction == null) {
			beginTransactionImpl(command, register = true, allowNewSnapshot = true)
			commitTransaction()
		} else {
			command.setTags(*state.tags.toTypedArray())
			state.transaction!!.add(command)
			// Registered commands have run already (e.g. a drag); they count as executed now
			CommandExecutionObserver.executed?.invoke(command)
			command.validate()
		}
	}

	override fun execute(command: Command) {
		LOG.trace("Execute command '${command.getDescription()}'")
		resetRedo()

		if (state.transaction == null) {
			beginTransactionImpl(command, register = false, allowNewSnapshot = true)
			commitTransaction()
		} else {
			command.setTags(*state.tags.toTypedArray())
			state.transaction!!.add(command)
			tryCommandExecution(command)
			command.validate()
		}
	}

	private fun tryCommandExecution(command: Command) {
		try {
			command.execute()
			CommandExecutionObserver.executed?.invoke(command)
		} catch (e: Throwable) {
			/** [AbstractPropertyCommand]s throw [IllegalArgumentException] intentionally. No need to log them. */
			if (command !is AbstractPropertyCommand<*>) {
				LOG.error("Exception in command execution: ${e.message}")
			}
			rollbackTransaction()
			throw e
		}
	}

	override fun undo() {
		if (!canUndo()) {
			throw IllegalStateException("no undoable command")
		}
		val snapshot = state.snapshots.peek()
		LOG.userTrail("Undo command '${snapshot.undoDescription}'")
		snapshot.undo(forRedo = true)

		transferUndoneSnapshotIfNecessary(storeForRedo = true)

		eventBus.post(CommandEvent(this, CommandEventType.UNDO))
	}

	private fun transferUndoneSnapshotIfNecessary(storeForRedo: Boolean) {
		val snapshot = state.snapshots.peek()
		if (snapshot.undoStack.empty && state.snapshots.size > 1) {
			state.snapshots.pop()
			if (storeForRedo) {
				state.redoSnapshots.push(snapshot)
			}
		}

		if (state.snapshots.empty) {
			addSnapshot()
		}
	}

	override fun redo() {
		if (!canRedo()) {
			throw IllegalStateException("no redoable command")
		}

		if (!state.snapshots.peek().canRedo) {
			state.snapshots.push(state.redoSnapshots.pop())
		}

		LOG.userTrail("Redo command '${state.snapshots.peek().redoDescription}'")
		state.snapshots.peek().redo()

		eventBus.post(CommandEvent(this, CommandEventType.REDO))
	}

	override fun beginTransaction(command: Command, register: Boolean) {
		beginTransactionImpl(command, register, allowNewSnapshot = false)
	}

	private fun beginTransactionImpl(command: Command, register: Boolean, allowNewSnapshot: Boolean) {
		LOG.trace("Begin transaction for '${command.getDescription()}'")
		if (state.transaction == null) {
			state.transaction = Transaction()

			if (allowNewSnapshot && !register) {
				addableSnapshot().add(state.transaction!!)
			} else {
				// Registered Command must always be added to the current Snapshot, because
				// the business layer has always performed the Command's logic (hence only registration),
				// and the resulting changes would be done twice in a Snapshot replay when it was
				// added to a new Snapshot. GitHub issue #369.
				state.snapshots.peek().add(state.transaction!!)
			}
		}
		state.transactionLevel++
		state.transaction?.let {
			command.setTags(*state.tags.toTypedArray())
			it.add(command)
			if (!register) {
				tryCommandExecution(command)
				command.validate()
			} else {
				CommandExecutionObserver.executed?.invoke(command)
			}
		}
	}

	override fun beginTransaction(descriptionKey: String, drawingView: DrawingView<*,*>?) {
		beginTransaction(TransactionCommand(descriptionKey, drawingView), register = true)
	}

	override fun commitTransaction() {
		if (state.transaction == null) {
			throw IllegalStateException("no transaction to commit")
		}
		state.transactionLevel--
		if (state.transactionLevel == 0) {
			LOG.trace("Commit transaction")
			resetRedo()
			eventBus.post(CommandEvent(this, CommandEventType.COMMIT_TRANSACTION))
			state.transaction = null
		}
	}

	override fun rollbackTransaction() {
		if (state.transaction == null) {
			throw IllegalStateException("no transaction to rollback")
		}
		LOG.debug("Rollback transaction")
		try {
			state.snapshots.peek().undo(forRedo = false)
		} catch (e: Throwable) {
			LOG.error("Error in undo during rollbackTransaction", e)
			throw e
		} finally {
			transferUndoneSnapshotIfNecessary(storeForRedo = false)
			state.transactionLevel = 0
			state.transaction = null
			// Undo, disabled while the transaction was open, applies to the history again
			eventBus.post(CommandEvent(this, CommandEventType.ROLLBACK_TRANSACTION))
		}
	}

	override fun getUndoDescription(): String? {
		if (!canUndo()) {
			return null
		}
		return state.snapshots.peek().undoDescription
	}

	override fun getRedoDescription(): String? {
		if (!canRedo()) {
			return null
		}
		return state.snapshots.peek().redoDescription
	}

	override fun openCheckpoint(name: String, dataHolder: UndoableDataHolder) {
		LOG.trace("Open checkpoint '$name'")
		states.push(State(name, dataHolder))
		addableSnapshot()
		eventBus.post(CommandEvent(this, CommandEventType.OPEN_CHECKPOINT))
	}

	override fun closeCheckpoint() {
		if (states.size < 2) {
			throw IllegalStateException("no checkpoint to close")
		}
		LOG.trace("Close checkpoint ${states.peek().name}")
		states.pop().dispose()
		eventBus.post(CommandEvent(this, CommandEventType.CLOSE_CHECKPOINT))
	}

	override fun addTag(name: String) {
		state.tags.add(name)
	}

	override fun removeTag(name: String) {
		state.tags.remove(name)
	}

	override fun hasCommandWithTag(name: String): Boolean =
		state.hasCommandWithTag(name)

	/** ---- [SourcingCommandManager] */

	private fun resetUndo() {
		state.snapshots.clear()
		state.historyDiscarded = false
	}

	private fun resetRedo() {
		if (!state.snapshots.empty) {
			state.snapshots.peek().resetRedo()
		}
		state.redoSnapshots.clear()
	}

	/**
	 * Checks if the current [Snapshot] is already too big and creates a new [Snapshot] if so. Returns in any case
	 * the [Snapshot] where a new [Command] can be added.
	 */
	private fun addableSnapshot(): Snapshot {
		if (state.snapshots.empty || maxSnapshotSizeReached) {
			if (maxSnapshotSizeReached) {
				LOG.userTrail("Max snapshot size $maxCommandCountPerSnapshot reached. Create new snapshot.")
			}
			addSnapshot()
		}
		return state.snapshots.peek()
	}

	// Visible for testing
	fun addSnapshot() {
		state.snapshots.push(Snapshot(createSnapshotData(), state.dataHolder))
		discardOldestSnapshotsIfNecessary()
	}

	/** Discards the oldest [Snapshot]s and their [Command]s if there are more than [maxSnapshotCount]. */
	private fun discardOldestSnapshotsIfNecessary() {
		while (state.snapshots.size > maxSnapshotCount) {
			LOG.userTrail("Max snapshot count $maxSnapshotCount reached. Discard oldest snapshot.")
			state.snapshots.items.removeAt(0).dispose()
			state.historyDiscarded = true
		}
	}

	private fun createSnapshotData(): Storable {
		LOG.trace("Create new snapshot")
		return StorableCloner.clone(state.dataHolder.getUndoableState()!!)
	}
}