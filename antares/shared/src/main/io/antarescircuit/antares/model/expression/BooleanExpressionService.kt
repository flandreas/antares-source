package io.antarescircuit.antares.model.expression

import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.truthtable.TruthTable
import io.antarescircuit.antares.model.truthtable.TruthTableActivationRecord
import io.antarescircuit.jabbah.base.EmptyHierarchyVisitor
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.dsl.*

/**
 * The result of parsing a list on individual boolean expression assignments.
 * Intended to be used for creating a [TruthTable] and calculating its output columns
 * according to the parsed output expressions.
 *
 * @param inputNames the list of all input variable names
 * @param outputs maps left side [Variable]s of output variable assignments to their result expression AST [Node] ready
 * to be interpreted by [BooleanExpressionInterpreter]
 */
data class BooleanExpressionParseResult(
	val inputNames: List<String>,
	val outputs: Map<Variable, Node>
)

/**
 * Provides domain-level methods for parsing [BooleanExpression]s, and for creating and
 * filling [TruthTable]s based on those [BooleanExpression]s.
 */
class BooleanExpressionService {

	/**
	 * Parses a list of boolean expressions..
	 * @param text the newline-separated expressions to be parsed
	 * @param singleCharIdentifier `true` if scanning/parsing should only recognize variable identifiers
	 * with a single character, so that AND operators can be omitted
	 * @throws DslError if parsing or semantic analysing fails
	 */
	fun parseExpressions(
		text: String,
		singleCharIdentifier: Boolean = false
	): BooleanExpressionParseResult {

		val ast = BooleanExpressionParser(expectAssignment = true, text, singleCharIdentifier).parse()
		val analyser = Analyser()
		ast.accept(analyser)

		return BooleanExpressionParseResult(analyser.inputNames, analyser.outputs)
	}

	/**
	 * Creates a [TruthTable] for the output created by [parseResult] and fills
	 * all output columns by interpreting the expression nodes in [BooleanExpressionParseResult].
	 */
	fun createTruthTable(parseResult: BooleanExpressionParseResult): TruthTable {
		val truthTable = TruthTable(
			inputColumnNames = parseResult.inputNames,
			outputColumnNames = parseResult.outputs.keys.map { createOutputColumnName(it) }
		)
		val activationRecord = TruthTableActivationRecord(truthTable)

		parseResult.outputs.values.onEachIndexed { index, node ->
			fillOutputColumn(truthTable, activationRecord,truthTable.inputColumnCount + index, node)
		}

		return truthTable
	}

	private fun createOutputColumnName(variable: Variable): String {
		val name = variable.token.value!!
		return if (variable.negated) {
			if (name.length > 1) {
				"!($name)"
			} else {
				"!$name"
			}
		} else {
			name
		}
	}

	/**
	 * Fills the output column with index [column] by interpreting the [expression] [Node]
	 * for every row in [truthTable]. Uses [activationRecord] to provide values for
	 * variables in [expression].
	 */
	private fun fillOutputColumn(
		truthTable: TruthTable,
		activationRecord: TruthTableActivationRecord,
		column: Int,
		expression: Node
	) {
		val memory = Memory(activationRecord)
		val interpreter = BooleanExpressionInterpreter(expression, memory)

		(0 until truthTable.rowsCount).forEach { row ->
			activationRecord.currentRow = row
			truthTable.setValue(row, column, Bit.of(interpreter.interpret() as Boolean))
		}
	}

	/**
	 * Used for parsing [BooleanExpression]s by extracting information about input names, output names
	 * and expression [Node]s. Also some semantic checks.
	 *
	 * @throws SemanticError if a semantic check fails
	 */
	private class Analyser : EmptyHierarchyVisitor() {

		val inputNames = mutableListOf<String>()
		val outputs = mutableMapOf<Variable, Node>()

		private var assignment: Assignment? = null

		override fun visitEnter(node: Any): Boolean {
			when (node) {
				is Assignment -> {
					val outputName = node.left.token.value as String
					if (outputs.any { it.key.token.value == outputName }) {
						throw SemanticError(node.left.location, Translations.getString("antares.booleanExpression.outputAlreadyDefined.msg"))
					} else if (inputNames.contains(outputName)) {
						throw SemanticError(node.left.location, Translations.getString("antares.booleanExpression.outputAsInput.msg"))
					} else {
						outputs[node.left] = node.right
						assignment = node
					}
				}
			}
			return true
		}

		override fun visitLeave(node: Any): Boolean {
			when (node) {
				is Assignment -> assignment = null
			}
			return true
		}

		override fun visit(node: Any): Boolean {
			when (node) {
				is Variable -> {
					val name = node.token.value!!
					if (outputs.any { it.key.token.value == name }) {
						if (node !== assignment?.left) {
							// Feedback, like Q = S + R'Q, has no truth table
							val key = if (name == assignment?.left?.token?.value) "outputInOwnExpression" else "outputAsInput"
							throw SemanticError(node.location, Translations.getString("antares.booleanExpression.$key.msg", name))
						}
					} else if (!inputNames.contains(name)) {
						inputNames.add(name)
					}
				}
			}
			return true
		}
	}
}