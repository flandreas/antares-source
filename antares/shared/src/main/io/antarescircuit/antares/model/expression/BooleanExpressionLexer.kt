package io.antarescircuit.antares.model.expression

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.dsl.BaseLexer
import io.antarescircuit.jabbah.base.dsl.BaseTokenType
import io.antarescircuit.jabbah.base.dsl.SyntaxError
import io.antarescircuit.jabbah.base.parser.Token
import io.antarescircuit.jabbah.base.dsl.DslLexer
import io.antarescircuit.jabbah.base.dsl.DslTokenType
import io.antarescircuit.jabbah.base.parser.TokenType

/** Token types of operator symbols that only boolean expressions know; [id] is the symbol shown in messages. */
enum class BooleanExpressionTokenType(override val id: String) : TokenType {
	AMPERSAND_AND("&"),
	DOT_AND("·"),
	BAR_OR("|"),
	TILDE_NOT("~"),
	CARET_XOR("^"),
	CIRCLED_XOR("⊕")
}

/**
 * Scans boolean expressions in all notations of [BooleanExpressionNotation], plus XOR (`^`, `⊕`, `XOR`), the
 * negated operators `NAND`, `NOR` and `XNOR`, and the aliases `&`, `·`, `|` and `~`.
 *
 * Operator words are only operators where a name would be an error, so texts written before these operators existed
 * keep their meaning (`Y = Xor + A`, `Nor = A`, `Y = true`):
 * - `AND`, `OR`, `NOT`, `and`, `or` and `not` are always operators, as they always were.
 * - Other binary operator words (`XOR`, `nand`, `Xor`, …) are operators between operands: after an operand, unless
 *   they are the output of the next assignment (`Y = A` on one line, `Xor = B` on the next).
 *
 * With [singleCharIdentifier], every other word is split into one-letter variables (`AB` is `A` and `B`). There, words
 * in capitals or lower case are operators only when they stand apart, before an operand on the same line: binary ones
 * after an operand (`A xor B`, while `AB'XOR` and `A xor` are letters), and `NOT`/`not` where an operand or a line
 * starts (`NOT A`, while `Y = NOT` and `A NOT B` are letters).
 */
class BooleanExpressionLexer(
	text: String,
	val singleCharIdentifier: Boolean = false
): BaseLexer(text) {

	companion object {
		// General
		private val ASSIGN_TOKEN = Token<Unit>(DslTokenType.ASSIGN)
		private val LPAREN_TOKEN = Token<Unit>(DslTokenType.LPAREN)
		private val RPAREN_TOKEN = Token<Unit>(DslTokenType.RPAREN)

		// Arithmetic notation
		private val MULTIPLY_TOKEN = Token<Unit>(DslTokenType.MULTIPLY)
		private val PLUS_TOKEN = Token<Unit>(DslTokenType.PLUS)
		private val SINGLE_QUOTE_TOKEN = Token<Unit>(BaseTokenType.SINGLE_QUOTE)

		// Logic notation
		private val LOGIC_AND_TOKEN = Token<Unit>(DslTokenType.LOGIC_AND)
		private val LOGIC_OR_TOKEN = Token<Unit>(DslTokenType.LOGIC_OR)
		private val LOGIC_NOT_TOKEN = Token<Unit>(DslTokenType.LOGIC_NOT)

		// Programming notation
		private val PROGRAMMING_AND_TOKEN = Token<Unit>(DslTokenType.PROGRAMMING_AND)
		private val PROGRAMMING_OR_TOKEN = Token<Unit>(DslTokenType.PROGRAMMING_OR)
		private val PROGRAMMING_NOT_TOKEN = Token<Unit>(DslTokenType.PROGRAMMING_NOT)

		// Further symbols
		private val AMPERSAND_TOKEN = Token<Unit>(BooleanExpressionTokenType.AMPERSAND_AND)
		private val DOT_TOKEN = Token<Unit>(BooleanExpressionTokenType.DOT_AND)
		private val BAR_TOKEN = Token<Unit>(BooleanExpressionTokenType.BAR_OR)
		private val TILDE_TOKEN = Token<Unit>(BooleanExpressionTokenType.TILDE_NOT)
		private val CARET_TOKEN = Token<Unit>(BooleanExpressionTokenType.CARET_XOR)
		private val CIRCLED_XOR_TOKEN = Token<Unit>(BooleanExpressionTokenType.CIRCLED_XOR)

		// Operator words, in any case
		private val OPERATOR_WORDS: Map<String, Token<Any>> = mapOf(
			"AND" to DslLexer.AND_TOKEN,
			"OR" to DslLexer.OR_TOKEN,
			"NOT" to DslLexer.NOT_TOKEN,
			"XOR" to DslLexer.XOR_TOKEN,
			"NAND" to DslLexer.NAND_TOKEN,
			"NOR" to DslLexer.NOR_TOKEN,
			"XNOR" to DslLexer.XNOR_TOKEN
		)

		/** The operator words that are reserved in capitals and lower case, also where a name could stand. */
		private val RESERVED = setOf("AND", "OR", "NOT")

		/** Token types that end an operand, so that a binary operator may follow. */
		private val OPERAND_END = setOf<TokenType>(BaseTokenType.ID, BaseTokenType.LITERAL, DslTokenType.RPAREN, BaseTokenType.SINGLE_QUOTE)
	}

	/** The type of the last token scanned (not peeked), to tell an operator word from a name. */
	private var lastType: TokenType? = null

	/** Also locates the end of the text, so errors there point after the last token. */
	override fun nextToken(state: State): Token<Any> =
		super.nextToken(state).also {
			if (it === EOF_TOKEN) recordLocation(state)
			if (!isPeeking(state)) lastType = it.type
		}

	override fun nextTokenImpl(state: State): Token<Any> {
		val next = peek(state)
		when (state.currentChar!!) {
			// General
			'=' -> return advanceWith(state, ASSIGN_TOKEN)
			'(' -> return advanceWith(state, LPAREN_TOKEN)
			')' -> return advanceWith(state, RPAREN_TOKEN)

			// Arithmetic notation (’ and ′ as typed by some keyboards and word processors)
			'*', '·', '⋅' -> return advanceWith(state, if (state.currentChar == '*') MULTIPLY_TOKEN else DOT_TOKEN)
			'+' -> return advanceWith(state, PLUS_TOKEN)
			'\'', '’', '′' -> return advanceWith(state, SINGLE_QUOTE_TOKEN)

			// Logic notation
			'∧' -> return advanceWith(state, LOGIC_AND_TOKEN)
			'∨' -> return advanceWith(state, LOGIC_OR_TOKEN)
			'¬' -> return advanceWith(state, LOGIC_NOT_TOKEN)
			'⊕' -> return advanceWith(state, CIRCLED_XOR_TOKEN)

			// Programming notation
			'&' -> return if (next == '&') twoChars(state, PROGRAMMING_AND_TOKEN) else advanceWith(state, AMPERSAND_TOKEN)
			'|' -> return if (next == '|') twoChars(state, PROGRAMMING_OR_TOKEN) else advanceWith(state, BAR_TOKEN)
			'!' -> return advanceWith(state, PROGRAMMING_NOT_TOKEN)
			'~' -> return advanceWith(state, TILDE_TOKEN)
			'^' -> return advanceWith(state, CARET_TOKEN)
		}

		return super.nextTokenImpl(state)
	}

	override fun literal(state: State): Token<Any> = literalToken(booleanLiteral(state))

	/** Scans a keyword, or a variable name: the whole word, or only its first letter with [singleCharIdentifier]. */
	@Suppress("UNCHECKED_CAST")
	override fun id(state: State): Token<String> {
		var length = 0
		while (peek(state, length)?.let(::isIdChar) == true) length++
		val word = text.substring(state.pos, state.pos + length)
		val keyword = keyword(state, word)
		val idLength = if (keyword == null && singleCharIdentifier) 1 else length
		repeat(idLength) { advance(state) }
		return (keyword ?: idToken(word.substring(0, idLength))) as Token<String>
	}

	/** Returns the operator [word] at the current position stands for, or `null` if it is a name (see class doc). */
	private fun keyword(state: State, word: String): Token<Any>? {
		val upper = word.uppercase()
		val token = OPERATOR_WORDS[upper] ?: return null
		val conventional = word == upper || word == word.lowercase()
		val before = text.getOrNull(state.pos - 1)
		val after = state.pos + word.length
		return when {
			!singleCharIdentifier -> token.takeIf {
				conventional && upper in RESERVED || upper != "NOT" && lastType in OPERAND_END && !outputFollows(after)
			}
			!conventional || before != null && isIdChar(before) -> null
			upper == "NOT" -> token.takeIf { (lastType !in OPERAND_END || startsLine(state.pos)) && operandFollowsOnLine(after) }
			else -> token.takeIf { lastType in OPERAND_END && before?.isWhitespace() == true && operandFollowsOnLine(after) }
		}
	}

	/** Returns `true` if `=` or `'` follows [pos], so a word before it is an output. */
	private fun outputFollows(pos: Int): Boolean =
		text.drop(pos).firstOrNull { !it.isWhitespace() }.let { it == '=' || it == '\'' || it == '’' || it == '′' }

	/** Returns `true` if only blanks are before [pos] on its line. */
	private fun startsLine(pos: Int): Boolean = text.take(pos).lastOrNull { it != ' ' && it != '\t' }.let { it == null || it == '\n' }

	/** Returns `true` if an operand starts after [pos] on the same line. */
	private fun operandFollowsOnLine(pos: Int): Boolean =
		text.drop(pos).firstOrNull { it != ' ' && it != '\t' }.let { it != null && (it.isLetterOrDigit() || it in "(!¬~") }

	private fun isIdChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

	private fun twoChars(state: State, token: Token<Any>): Token<Any> {
		advance(state)
		return advanceWith(state, token)
	}

	private fun booleanLiteral(state: State): Boolean =
		when (val value = long(state)) {
			0L -> false
			1L -> true
			else -> throw SyntaxError(
				state.location,
				Translations.getString("antares.booleanExpression.constant.msg", "$value"))
		}
}
