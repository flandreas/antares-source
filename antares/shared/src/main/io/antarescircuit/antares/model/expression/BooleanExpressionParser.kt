package io.antarescircuit.antares.model.expression

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.dsl.*
import io.antarescircuit.jabbah.base.dsl.BaseTokenType.*
import io.antarescircuit.jabbah.base.dsl.DslLexer.Companion.NOT_TOKEN
import io.antarescircuit.jabbah.base.dsl.DslLexer.Companion.OR_TOKEN
import io.antarescircuit.jabbah.base.dsl.DslTokenType.*
import io.antarescircuit.jabbah.base.parser.AbstractParser
import io.antarescircuit.jabbah.base.parser.TextLocation
import io.antarescircuit.jabbah.base.parser.Token
import io.antarescircuit.jabbah.base.parser.TokenType

/**
 * Parses sentences of the following grammar and creates a corresponding AST.
 *
 * <pre>
 *     assignmentList : assignment
 *               | assignment assignmentList
 *     assignment : output "=" expr
 *     output : outputVar
 *            | prefixNotOp outputVar
 *            | outputVar postfixNotOp
 *     outputVar : ["("] variable [")"]
 *     expr : xorTerm (orOp xorTerm)*
 *     xorTerm : term (xorOp term)*
 *     term : factor (andOp factor)*
 *     factor : literal
 *            | "(" expr ")"
 *            | factor postfixNotOp
 *            | prefixNotOp factor
 *            | variable
 *     orOp : "+" | "∨" | "||" | "|" | "OR" | "NOR"
 *     xorOp : "^" | "⊕" | "XOR" | "XNOR"
 *     andOp : "*" | "·" | "∧ | "&&" | "&" | "AND" | "NAND"
 *     postfixNotOp: "'"
 *     prefixNotOp: "¬" | "!" | "~" | "NOT"
 *     literal: "0" | "1"
 *     variable : identifier
 *     identifier : LETTER (LETTER | DIGIT)*
 * </pre>
 *
 * [BooleanExpressionLexer] tells operator words from names. `A NAND B` is parsed as `NOT (A AND B)`, likewise NOR
 * and XNOR, so the AST only contains AND, OR, XOR and NOT.
 *
 * If [singleCharIdentifier] is `true`, the following EBNF production rules apply instead:
 *
 * <pre>
 *     term : factor ([andOp] factor)*
 *     identifier : LETTER
 * </pre>
 */
class BooleanExpressionParser(
	private val expectAssignment: Boolean,
	lexer: BooleanExpressionLexer,
	private val singleCharIdentifier: Boolean = lexer.singleCharIdentifier
) : AbstractParser(lexer) {

	constructor(
		expectAssignment: Boolean,
		text: String,
		singleCharIdentifier: Boolean = false
	): this(expectAssignment, BooleanExpressionLexer(text, singleCharIdentifier))

	companion object {
		private val OR_OPERATORS = setOf<TokenType>(PLUS, LOGIC_OR, PROGRAMMING_OR, BooleanExpressionTokenType.BAR_OR, OR, NOR)
		private val XOR_OPERATORS = setOf<TokenType>(BooleanExpressionTokenType.CARET_XOR, BooleanExpressionTokenType.CIRCLED_XOR, XOR, XNOR)
		private val AND_OPERATORS = setOf<TokenType>(
			MULTIPLY, BooleanExpressionTokenType.DOT_AND, LOGIC_AND, PROGRAMMING_AND, BooleanExpressionTokenType.AMPERSAND_AND,
			AND, NAND
		)
		private val PREFIX_NOT_OPERATORS = setOf<TokenType>(LOGIC_NOT, PROGRAMMING_NOT, BooleanExpressionTokenType.TILDE_NOT, NOT)
		private val POSTFIX_NOT_OPERATORS = setOf<TokenType>(SINGLE_QUOTE)
		/** Tokens that can start a factor, so a factor right after another one lacks an operator. */
		private val FACTOR_START = setOf<TokenType>(ID, LITERAL, LPAREN) + PREFIX_NOT_OPERATORS
		private val NEGATED_OPERATORS = setOf<TokenType>(NAND, NOR, XNOR)
		private val XOR_TOKEN = Token<String>(XOR)

		private fun message(key: String, vararg params: Any): String =
			Translations.getString("antares.booleanExpression.$key.msg", *params)
	}

	/** The row of the last eaten token, to tell a missing operator from the next assignment. */
	private var lastRow = 0

	override fun parse(): Node = if (expectAssignment) {
		Compound(lexer.location, assignmentList())
	} else {
		expr().also { if (currentToken!!.type != EOF) throw unexpected() }
	}

	private fun next(type: TokenType = currentToken!!.type) {
		lastRow = lexer.location.row
		eat(type)
	}

	private fun assignmentList(): List<Node> {
		val list = mutableListOf<Node>(assignment())
		while (currentToken!!.type != EOF) {
			list.add(assignment())
		}
		return list
	}

	private fun assignment(): Assignment {
		lexer.location.let { location ->
			// Another factor on the line of the previous expression means an operator is missing between them
			val token = currentToken!!
			val afterExpression = lastRow == location.row
			val variable = try {
				output()
			} catch (e: SyntaxError) {
				throw if (afterExpression) missingOperator(location, token) else e
			}
			if (currentToken!!.type != ASSIGN) {
				throw when {
					afterExpression -> missingOperator(location, token)
					singleCharIdentifier && currentToken!!.type == ID -> SyntaxError(lexer.location, message("assignSingleChar", variable.token.value!!))
					else -> SyntaxError(lexer.location, message("assignExpected", variable.token.value!!))
				}
			}
			next(ASSIGN)
			val right = expr()
			return Assignment(location, variable, right)
		}
	}

	private fun missingOperator(location: TextLocation, token: Token<Any>): SyntaxError = when {
		token.type !in FACTOR_START -> SyntaxError(location, message("unexpected", describe(token)))
		singleCharIdentifier || token.type != ID -> SyntaxError(location, message("missingOperator", describe(token)))
		else -> SyntaxError(location, message("missingOperatorMultiChar", describe(token)))
	}

	private fun output(): Variable {

		var variable = if (currentToken!!.type in PREFIX_NOT_OPERATORS) {
			next()
			outputVar(negated = true)
		} else {
			outputVar()
		}

		if (currentToken!!.type in POSTFIX_NOT_OPERATORS) {
			next()
			variable = variable.negate()
		}

		return variable
	}

	private fun outputVar(negated: Boolean = false): Variable {
		return if (currentToken!!.type == LPAREN) {
			val open = lexer.location
			next(LPAREN)
			val variable = variable(negated)
			closingParenthesis(open)
			variable
		} else {
			variable(negated)
		}
	}

	private fun expr(): Node {
		var node = xorTerm()
		while (currentToken!!.type in OR_OPERATORS) {
			node = binaryOperation(node, OR_TOKEN, ::xorTerm)
		}
		return node
	}

	private fun xorTerm(): Node {
		var node = term()
		while (currentToken!!.type in XOR_OPERATORS) {
			node = binaryOperation(node, XOR_TOKEN, ::term)
		}
		return node
	}

	/** Parses the operator and its right operand with [right], negating NAND, NOR and XNOR. */
	private fun binaryOperation(left: Node, op: Token<String>, right: () -> Node): Node {
		lexer.location.let { location ->
			val negated = currentToken!!.type in NEGATED_OPERATORS
			next()
			val node = BinaryOperation(location, left = left, op = op, right = right())
			return if (negated) UnaryOperation(location, NOT_TOKEN, node) else node
		}
	}

	private fun term(): Node {
		var node = factor()
		// With single-character variables, a factor right after another one on the same line is ANDed
		while (currentToken!!.type in AND_OPERATORS ||
			singleCharIdentifier && currentToken!!.type in FACTOR_START && lexer.location.row == lastRow
		) {
			node = if (currentToken!!.type in AND_OPERATORS) {
				binaryOperation(node, DslLexer.AND_TOKEN, ::factor)
			} else {
				BinaryOperation(lexer.location, left = node, op = DslLexer.AND_TOKEN, right = factor())
			}
		}
		return node
	}

	private fun factor(): Node {
		lexer.location.let { location ->
			val token = currentToken!!

			if (currentToken!!.type in PREFIX_NOT_OPERATORS) {
				next()
				return UnaryOperation(location, NOT_TOKEN, factor())
			}

			var node = when (token.type) {
				LITERAL -> literal()
				LPAREN -> {
					next(LPAREN)
					val node = expr()
					closingParenthesis(location)
					node
				}
				ID -> variable()
				else -> throw if (token.type == EOF) {
					SyntaxError(location, message("operandAtEnd"))
				} else {
					SyntaxError(location, message("operandExpected", describe(token)))
				}
			}

			while (currentToken!!.type in POSTFIX_NOT_OPERATORS) {
				next()
				node = UnaryOperation(location, NOT_TOKEN, node)
			}

			return node
		}
	}

	private fun closingParenthesis(open: TextLocation) {
		if (currentToken!!.type != RPAREN) {
			throw SyntaxError(lexer.location, message("closingParenthesis", open.column))
		}
		next(RPAREN)
	}

	private fun literal(): Node {
		val literal = Literal(lexer.location, currentToken!!)
		next(LITERAL)
		return literal
	}

	private fun variable(negated: Boolean = false): Variable = Variable(lexer.location, identifier(), negated)

	private fun identifier(): Token<String> {
		val identifier = currentToken!!.cast<String>()
		if (identifier.type != ID) {
			throw if (identifier.type == EOF) {
				SyntaxError(lexer.location, message("outputAtEnd"))
			} else {
				SyntaxError(lexer.location, message("outputExpected", describe(identifier)))
			}
		}
		next(ID)
		return identifier
	}

	private fun unexpected(): SyntaxError = SyntaxError(lexer.location, message("unexpected", describe(currentToken!!)))

	/** Returns how [token] is shown in messages: names and constants as written, keywords in capitals. */
	private fun describe(token: Token<Any>): String = when (token.type) {
		ID -> token.value.toString()
		LITERAL -> if (token.value == true) "1" else "0"
		else -> token.type.id.let { id -> if (id.all { it.isLetter() }) id.uppercase() else id }
	}
}
