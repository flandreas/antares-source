package io.antarescircuit.antares.model.testcase.parser

import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.dsl.BaseTokenType
import io.antarescircuit.jabbah.base.parser.AbstractLexer
import io.antarescircuit.jabbah.base.parser.TokenType
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TestcaseLexerTest {

    @Test
    fun shouldPreserveRowBoundariesAfterInlineComments() {
        for (newline in listOf("\n", "\r\n")) {
            val lexer = TestcaseLexer("I O // Header${newline}0 0// First row${newline}1 1 // Final row")

            assertId("I", lexer)
            assertId("O", lexer)
            assertToken(BaseTokenType.EOL, lexer)
            assertEquals(1, lexer.location.row)
            assertLong(0L, lexer)
            assertLong(0L, lexer)
            assertToken(BaseTokenType.EOL, lexer)
            assertEquals(2, lexer.location.row)
            assertLong(1L, lexer)
            assertLong(1L, lexer)
            assertToken(BaseTokenType.EOF, lexer)
        }
    }

	@BeforeTest
	fun setup() {
		Translations.withAnyKey()
	}

	@Test
	fun shouldScanRun() {
		val lexer = TestcaseLexer("""
			run {
				0 1
			}
		""".trimIndent())

		assertToken(TestcaseTokenType.RUN, lexer)
		assertToken(TestcaseTokenType.LCURLEY, lexer)
		assertToken(BaseTokenType.EOL, lexer)
		assertLong(0L, lexer)
		assertLong(1L, lexer)
		assertToken(BaseTokenType.EOL, lexer)
		assertToken(TestcaseTokenType.RCURLEY, lexer)
	}

	@Test
	fun shouldScanIdentifiers() {
		val lexer = TestcaseLexer("I1 I2 O")
		assertId("I1", lexer)
		assertId("I2", lexer)
		assertId("O", lexer)
	}

	@Test
	fun shouldScanInOutAsInput() {
		val lexer = TestcaseLexer("I1 >IO O")
		assertId("I1", lexer)
		assertToken(TestcaseTokenType.GREATER, lexer)
		assertId("IO", lexer)
		assertId("O", lexer)
	}

	@Test
	fun shouldScanInOutAsOutput() {
		val lexer = TestcaseLexer("I1 <IO O")
		assertId("I1", lexer)
		assertToken(TestcaseTokenType.SMALLER, lexer)
		assertId("IO", lexer)
		assertId("O", lexer)
	}

	@Test
	fun shouldScanXandZasIdentifiers() {
		val lexer = TestcaseLexer("X X2 Z")
		assertId("X", lexer)
		assertId("X2", lexer)
		assertId("Z", lexer)
	}

	@Test
	fun shouldScanLoopWithExpressions() {
		val lexer = TestcaseLexer("A O\nloop xi 0..3 { (~xi << 1 >> 2) ^(-1 + 2 * 3 & 4 | 5) x }")
		assertId("A", lexer)
		assertId("O", lexer)
		assertToken(BaseTokenType.EOL, lexer)
		assertToken(TestcaseTokenType.LOOP, lexer)
		assertId("xi", lexer)
		assertLong(0L, lexer)
		assertToken(TestcaseTokenType.RANGE, lexer)
		assertToken(TestcaseTokenType.DECIMAL_LITERAL, lexer)
		assertToken(TestcaseTokenType.LCURLEY, lexer)
		assertToken(TestcaseTokenType.LPAREN, lexer)
		assertToken(TestcaseTokenType.TILDE, lexer)
		assertId("xi", lexer)
		assertToken(TestcaseTokenType.SHIFT_LEFT, lexer)
		assertLong(1L, lexer)
		assertToken(TestcaseTokenType.SHIFT_RIGHT, lexer)
		assertToken(TestcaseTokenType.DECIMAL_LITERAL, lexer)
		assertToken(TestcaseTokenType.RPAREN, lexer)
		assertToken(TestcaseTokenType.CARET, lexer)
		assertToken(TestcaseTokenType.LPAREN, lexer)
		assertToken(TestcaseTokenType.MINUS, lexer)
		assertLong(1L, lexer)
		assertToken(TestcaseTokenType.PLUS, lexer)
		assertToken(TestcaseTokenType.DECIMAL_LITERAL, lexer)
		assertToken(TestcaseTokenType.MULTIPLY, lexer)
		assertToken(TestcaseTokenType.DECIMAL_LITERAL, lexer)
		assertToken(TestcaseTokenType.AMPERSAND, lexer)
		assertToken(TestcaseTokenType.DECIMAL_LITERAL, lexer)
		assertToken(TestcaseTokenType.VERTICAL_BAR, lexer)
		assertToken(TestcaseTokenType.DECIMAL_LITERAL, lexer)
		assertToken(TestcaseTokenType.RPAREN, lexer)
		assertToken(TestcaseTokenType.DONT_CARE, lexer)
		assertToken(TestcaseTokenType.RCURLEY, lexer)
	}

	private fun assertToken(type: TokenType, lexer: AbstractLexer) {
		assertEquals(type, lexer.nextToken().type)
	}

	private fun assertLong(value: Long, lexer: AbstractLexer) {
		val token = lexer.nextToken()
		assertEquals(TestcaseTokenType.DECIMAL_LITERAL, token.type)
		assertEquals(DigitalSignalFactory.of(BitWidth.BW_1, value), token.value)
	}

	private fun assertId(name: String, lexer: AbstractLexer) {
		val token = lexer.nextToken()
		assertEquals(BaseTokenType.ID, token.type)
		assertEquals(name, token.value)
	}

}
