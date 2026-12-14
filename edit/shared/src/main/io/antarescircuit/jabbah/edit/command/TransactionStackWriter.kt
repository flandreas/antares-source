package io.antarescircuit.jabbah.edit.command

import io.antarescircuit.jabbah.edit.Command

internal class TransactionStackWriter(title: String) {
    private val out = StringBuilder()

    init {
        out.appendLine(title)
    }

    fun beginTransaction() {
        out.appendLine("# Transaction")
    }

    fun write(command: Command, failed: Boolean = false) {
        out.append(if (failed) "-- FAILED " else "-- ")
        // A missing component can also break the description. Preserve the original replay error.
        val description = runCatching { command.getDetailedDescription() }
            .recoverCatching { command.getDescription() }
            .getOrDefault("<description unavailable>")
        out.appendLine(description)
    }

    override fun toString(): String = out.toString()
}
