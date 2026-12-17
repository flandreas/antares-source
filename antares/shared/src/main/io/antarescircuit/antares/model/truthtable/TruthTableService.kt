package io.antarescircuit.antares.model.truthtable

import io.antarescircuit.antares.model.expression.BooleanExpression
import io.antarescircuit.antares.model.expression.BooleanExpressionNotation
import io.antarescircuit.antares.model.expression.StandardBooleanExpressionWriter
import io.antarescircuit.antares.model.quinemccluskey.CNF
import io.antarescircuit.antares.model.quinemccluskey.DNF
import io.antarescircuit.antares.model.quinemccluskey.DnfToBooleanExpression
import io.antarescircuit.antares.model.quinemccluskey.minimizeToCNF
import io.antarescircuit.antares.model.quinemccluskey.minimizeToDNF
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule

/** Domain-level service for dealing with [TruthTable]. */
class TruthTableService(
	private val properties: Properties = BaseModule.properties
) {

	companion object {
		const val PROP_TRUTH_TABLE_MAX_INPUTS = "antares.truthTable.maxInputs"
		const val PROP_TRUTH_TABLE_MAX_OUTPUTS = "antares.truthTable.maxOutputs"

		private val OUTPUT_REGEX = "!?[a-zA-Z][0-9a-zA-Z]*|!\\([a-zA-Z][0-9a-zA-Z]*\\)".toRegex()
	}

	/**
	 * Creates a new [TruthTable] based on the user-provided input arguments.
	 * Performs all the necessary validations and throws an exception when any
	 * domain requirement is violated by the given arguments
	 *
	 * @param name the name of the [TruthTable] in the current language
	 * @param inputNames a comma-separated list of the input names
	 * @param outputNames a comma-separated list of the output names
	 * @throws [IllegalArgumentException] if a domain requirement is violated. The exception message is translated
	 * into the user's language and can be displayed in the UI.
	 */
	fun createWithUserInput(
		name: String,
		inputNames: String,
		outputNames: String
	): TruthTable {
		val maxInputs = properties.getInt(PROP_TRUTH_TABLE_MAX_INPUTS)
		val maxOutputs = properties.getInt(PROP_TRUTH_TABLE_MAX_OUTPUTS)

		check(name.trim().isNotEmpty()) { Translations.getString("library.newTruthTable.error.nameEmpty") }

		val inputs = inputNames.split(',').map { it.trim() }.filter { it.isNotBlank() }
		if (inputs.isEmpty()) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.inputsEmpty"))
		}
		if (inputs.size > maxInputs) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.maxInputs", maxInputs))
		}
		if (inputs.distinct().size != inputs.size) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.duplicateInput", maxInputs))
		}
		inputs.forEach {
			if (!checkInputName(it)) {
				throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.illegalInputName", it))
			}
		}

		val outputs = outputNames.split(',').map { it.trim() }.filter { it.isNotBlank() }
		if (outputs.isEmpty()) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.outputsEmpty"))
		}
		if (outputs.size > maxOutputs) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.maxOutputs", maxOutputs))
		}
		if (outputs.distinct().size != outputs.size) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.duplicateOutput", maxInputs))
		}
		if (inputs.any { outputs.contains(it) }) {
			throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.intersection", maxOutputs))
		}
		outputs.forEach {
			if (!checkOutputName(it)) {
				throw IllegalArgumentException(Translations.getString("library.newTruthTable.error.illegalOutputName", it))
			}
		}

		return TruthTable(name, inputs, outputs)
	}

	private fun checkInputName(name: String): Boolean =
		name.first().isLetter() && name.all { it.isLetterOrDigit() }

	private fun checkOutputName(name: String): Boolean = OUTPUT_REGEX.matches(name)

	fun generateDnfs(truthTable: TruthTable): List<DNF> =
		(truthTable.inputColumnCount until truthTable.columnCount).map { generateDnf(truthTable, it) }

	/** Minimizes the function of the output [column] of [truthTable]. */
	fun generateDnf(truthTable: TruthTable, column: Int): DNF =
		with (truthTable) {
			minimizeToDNF(getMinTerms(column), getDontCares(column), inputColumnCount)
		}

	/** Generates the minimized product of sums of each output column of [truthTable]. */
	fun generateCnfs(truthTable: TruthTable): List<CNF> {
		with (truthTable) {
			return (inputColumnCount until inputColumnCount + outputColumnCount)
				.map { minimizeToCNF(getMaxTerms(it), getDontCares(it), inputColumnCount) }
		}
	}

	/**
	 * Generates the minimized [BooleanExpression]s of a [TruthTable] using the specified
	 * [BooleanExpressionNotation].
	 */
	fun generateExpressions(truthTable: TruthTable, notation: BooleanExpressionNotation): String =
		(truthTable.inputColumnCount until truthTable.columnCount)
			.joinToString("") { generateExpression(truthTable, it, notation) + "\n" }

	/** Writes [dnf], the minimized function of the output [column], as an assignment in [notation]. */
	fun generateExpression(
		truthTable: TruthTable,
		column: Int,
		notation: BooleanExpressionNotation,
		dnf: DNF = generateDnf(truthTable, column),
	): String =
		StandardBooleanExpressionWriter
			.ofNotation(notation)
			.write(
				truthTable, DnfToBooleanExpression(truthTable, dnf).build(), column,
				// The verbose notation's words would run together ("ANOT B") without their AND
				omitAndForSingleCharacterVariables = notation != BooleanExpressionNotation.VERBOSE &&
					io.antarescircuit.jabbah.base.module.BaseModule.properties.getBoolean(BooleanExpressionNotation.PROP_OMIT_AND),
			)
}