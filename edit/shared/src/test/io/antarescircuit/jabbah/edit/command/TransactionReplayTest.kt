package io.antarescircuit.jabbah.edit.command

import io.antarescircuit.jabbah.base.Translations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class TransactionReplayTest {
    @Test
    fun shouldLogPartialTransactionAndPreserveFailureWhenDescriptionNeedsMissingComponent() {
        Translations.withAnyKey()
        val failure = IllegalStateException("Missing wire")
        val transaction = Transaction()
        transaction.add(AppendCommand(ApplicationDummy(), "a"))
        transaction.add(object : AbstractCommand("connect") {
            override fun execute() = throw failure
            override fun getDetailedDescription(): String = error("Cannot describe missing wire")
        })
        transaction.add(ExceptionCommand())
        val log = TransactionStackWriter("Undo stack")

        assertSame(failure, assertFailsWith<IllegalStateException> { transaction.execute(log) })
        assertEquals("Undo stack\n# Transaction\n-- anyDescription\n-- FAILED connect\n", log.toString())
    }
}
