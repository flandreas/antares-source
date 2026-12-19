package io.antarescircuit.antares.model.expression

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.module.AntaresModelModule
import io.antarescircuit.antares.model.quinemccluskey.DnfToBooleanExpression
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.truthtable.TruthTable
import io.antarescircuit.jabbah.base.dsl.DslError
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The operators, keywords and error messages of boolean expressions, checked through the truth tables they define. */
class BooleanExpressionSyntaxTest {

	private val service = BooleanExpressionService()

	init {
		AntaresTestRule.configure()
	}

	/** Returns the first output of [text] as e.g. "0110", after checking its inputs (in order of appearance). */
	private fun column(text: String, singleChar: Boolean, vararg inputs: String): String {
		val result = service.parseExpressions(text, singleChar)
		assertEquals(inputs.toList(), result.inputNames, text)
		val table = service.createTruthTable(result)
		return table.getColumnValues(table.inputColumnCount).joinToString("") { if (it == Bit.True) "1" else "0" }
	}

	private fun bothModes(text: String, vararg inputs: String): String {
		val multiChar = column(text, false, *inputs)
		assertEquals(multiChar, column(text, true, *inputs), "$text with one-character variables")
		return multiChar
	}

	/** Returns the error of [text] as "row:column message". */
	private fun error(text: String, singleChar: Boolean = false): String {
		val e = assertFailsWith<DslError>(text) { service.parseExpressions(text, singleChar) }
		return "${e.location.row}:${e.location.column} ${e.message}"
	}

	@Test
	fun shouldRecognizeKeywordsInBothModes() {
		assertEquals("0001", bothModes("Y = S AND B", "S", "B"))
		assertEquals("0001", bothModes("y = s And b", "s", "b"))
		assertEquals("00110101", bothModes("Y = (NOT S AND A) OR (S AND B)", "S", "A", "B"))
		assertEquals("00110101", bothModes("Y = (not S and A) or (S and B)", "S", "A", "B"))
		assertEquals("01", bothModes("Y = A AND true", "A"))
		assertEquals("01", bothModes("Y = A OR False", "A"))
	}

	@Test
	fun shouldParseXorAndNegatedOperators() {
		listOf("A xor B", "A XOR B", "A Xor B", "A ^ B", "A ⊕ B", "(A)^(B)").forEach {
			assertEquals("0110", bothModes("Y = $it", "A", "B"), it)
		}
		assertEquals("1001", bothModes("Y = A XNOR B", "A", "B"))
		assertEquals("1110", bothModes("Y = A NAND B", "A", "B"))
		assertEquals("1000", bothModes("Y = A nor B", "A", "B"))
	}

	@Test
	fun shouldParseSymbolAliases() {
		assertEquals("0001", bothModes("Y = A & B", "A", "B"))
		assertEquals("0001", bothModes("Y = A · B", "A", "B"))
		assertEquals("0111", bothModes("Y = A | B", "A", "B"))
		assertEquals("0100", bothModes("Y = ~A & B", "A", "B"))
		assertEquals("0100", bothModes("Y = A’ * B", "A", "B"))
		assertEquals("01", bothModes("Y = A''", "A"))
	}

	@Test
	fun shouldGiveXorPrecedenceBetweenAndAndOr() {
		assertEquals("00011110", bothModes("Y = A ^ B * C", "A", "B", "C"))
		assertEquals("01101111", bothModes("Y = A + B ^ C", "A", "B", "C"))
		assertEquals("01010110", column("Y = AB XOR C", true, "A", "B", "C"))
		assertEquals("01010110", column("Y = AB ⊕ C", true, "A", "B", "C"))
	}

	@Test
	fun shouldParseAllNotationSamples() {
		val samples = BooleanExpressionNotation.entries.map { it.toString() } + listOf(
			"A * B' + A' * B",
			"(A ∧ ¬B) ∨ (¬A ∧ B)",
			"(A && !B) || (!A && B)",
			"(A AND NOT B) OR (NOT A AND B)",
		)
		samples.forEach { assertEquals("0110", bothModes("Y = $it", "A", "B"), it) }
		assertEquals("0110", column("Y = AB' + A'B", true, "A", "B"))
		assertEquals("0110", column("Y = A¬B ∨ ¬AB", true, "A", "B"))
	}

	/** Minimized expressions in every notation must parse back to their truth table. */
	@Test
	fun shouldParseWrittenExpressions() {
		val random = Random(42)
		listOf(listOf("A", "B", "C"), listOf("IN", "B", "EN")).forEach { inputs ->
			repeat(20) {
				val table = TruthTable(inputColumnNames = inputs, outputColumnNames = listOf("X", "!Y"))
				for (row in 0 until table.rowsCount) {
					table.setValue(row, 3, Bit.of(random.nextBoolean()))
					table.setValue(row, 4, Bit.of(random.nextBoolean()))
				}
				BooleanExpressionNotation.entries.forEach { notation ->
					listOf(false, true).forEach { omitAnd ->
						val text = (3..4).joinToString("\n") { column ->
							val dnf = AntaresModelModule.truthTableService.generateDnf(table, column)
							StandardBooleanExpressionWriter.ofNotation(notation).write(
								table, DnfToBooleanExpression(table, dnf).build(), column,
								omitAnd && notation != BooleanExpressionNotation.VERBOSE
							)
						}
						assertSameFunctions(table, text, singleChar = omitAnd && table.allInputNamesAreSingleChar)
					}
				}
			}
		}
	}

	private fun assertSameFunctions(expected: TruthTable, text: String, singleChar: Boolean) {
		val actual = service.createTruthTable(service.parseExpressions(text, singleChar))
		val inputs = (0 until expected.inputColumnCount).map { expected.getColumnName(it) }
		for (row in 0 until actual.rowsCount) {
			// The parsed table only has the inputs used, in their order of appearance
			val bits = (0 until actual.inputColumnCount).associate { actual.getColumnName(it) to actual.getValue(row, it) }
			val expectedRows = (0 until expected.rowsCount).filter { r ->
				inputs.indices.all { i -> bits[inputs[i]]?.let { it == expected.getValue(r, i) } ?: true }
			}
			for (output in 0 until actual.outputColumnCount) {
				val value = actual.getValue(row, actual.inputColumnCount + output)
				expectedRows.forEach { r ->
					assertEquals(expected.getValue(r, expected.inputColumnCount + output), value, "$text, row $r")
				}
			}
		}
	}

	@Test
	fun shouldPointAtMissingOperators() {
		assertTrue(error("Y = S'A + SB").startsWith("1:7 "), error("Y = S'A + SB"))
		assertTrue(error("Y = A B").startsWith("1:7 "))
		assertTrue(error("X = A\nY = A B C").startsWith("2:7 "))
	}

	@Test
	fun shouldPointAtOtherErrors() {
		assertTrue(error("Y = (A + B").startsWith("1:11 "), error("Y = (A + B"))
		assertTrue(error("Y = A +").startsWith("1:8 "), error("Y = A +"))
		assertTrue(error("Y = A + * B").startsWith("1:9 "))
		assertTrue(error("A + B").startsWith("1:3 "))
		assertTrue(error("AND = B").startsWith("1:1 "))
		assertTrue(error("OUT = A", singleChar = true).startsWith("1:2 "))
		assertTrue(error("Y = A $ B").startsWith("1:7 "))
		assertTrue(error("Y = 2").startsWith("1:5 "))
	}
}
