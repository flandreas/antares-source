package io.antarescircuit.antares.model.expression

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.dsl.BaseLexer
import io.antarescircuit.jabbah.base.dsl.BaseTokenType
import io.antarescircuit.jabbah.base.dsl.SyntaxError
import io.antarescircuit.jabbah.base.parser.Token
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
 * Keywords (`AND`, `OR`, `NOT`, `XOR`, …, `TRUE`, `FALSE`) are case-insensitive and are recognized in both modes:
 * with [singleCharIdentifier], every other word is split into one-letter variables (`AB` is `A` and `B`).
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

		// Keywords, matched case-insensitively
		private val KEYWORDS: Map<String, Token<Any>> = mapOf(
			"AND" to Token<String>(DslTokenType.AND),
			"OR" to Token<String>(DslTokenType.OR),
			"NOT" to Token<String>(DslTokenType.NOT),
			"XOR" to Token<String>(DslTokenType.XOR),
			"NAND" to Token<String>(DslTokenType.NAND),
			"NOR" to Token<String>(DslTokenType.NOR),
			"XNOR" to Token<String>(DslTokenType.XNOR),
			"TRUE" to literalToken(true),
			"FALSE" to literalToken(false)
		)

		/** Returns `true` if [name] is an operator keyword or constant, so it can't name a variable. */
		fun isKeyword(name: String): Boolean = name.uppercase() in KEYWORDS
	}

	/** Also locates the end of the text, so errors there point after the last token. */
	override fun nextToken(state: State): Token<Any> =
		super.nextToken(state).also { if (it === EOF_TOKEN) recordLocation(state) }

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
		while (peek(state, length)?.let { it.isLetterOrDigit() || it == '_' } == true) length++
		val word = text.substring(state.pos, state.pos + length)
		val keyword = KEYWORDS[word.uppercase()]
		val idLength = if (keyword == null && singleCharIdentifier) 1 else length
		repeat(idLength) { advance(state) }
		return (keyword ?: idToken(word.substring(0, idLength))) as Token<String>
	}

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
