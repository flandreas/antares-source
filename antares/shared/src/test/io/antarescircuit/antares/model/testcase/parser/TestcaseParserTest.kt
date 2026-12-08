package io.antarescircuit.antares.model.testcase.parser

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.expression.assertAST
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalNotation
import io.antarescircuit.jabbah.base.dsl.SyntaxError
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class TestcaseParserTest {

    @Test
    fun shouldParseInlineCommentsOnHeaderAndVectors() {
        val parser = TestcaseParser("""
            A B O // Input and output names
            0 0 0 // First row
            0 1 1// Last row, without a trailing newline
        """.trimIndent())

        assertAST(parser.parse(), """
            TestScript
            - A,B,O
            - TestVector
            -- 0
            -- 0
            -- 0
            - TestVector
            -- 0
            -- 1
            -- 1
        """.trimIndent())
    }

    @Test
    fun shouldParseInlineCommentsInRunAndLoopBlocks() {
        val script = TestcaseParser("""
            C D Q '!Q' // Ports
            run { // Preserve state between rows
                // Initialize before clocking
                0 0 0 1 // Initial state
                loop i 0..1 { // Data values
                    ^1 (i) (i) (1 - i) // Capture data
                    ^0 (i) (i) (1 - i) // Hold data
                } // End loop
            } // End run, without a trailing newline
        """.trimIndent()).parse() as TestScript

        val run = assertIs<RunNode>(script.children.single())
        assertEquals(2, run.children.size)
        val initial = assertIs<TestVectorNode>(run.children.first())
        assertEquals(listOf("0", "0", "0", "1"), initial.values.map { it.toString() })
        val loop = assertIs<LoopNode>(run.children.last())
        assertEquals("i", loop.variable)
        assertEquals(2, loop.children.size)
        assertEquals(listOf("^1", "^0"), loop.children.map { (it as TestVectorNode).values.first().toString() })
        assertEquals(listOf(6, 7), loop.children.map { it.location.row })
    }

    @Test
    fun shouldPreserveXAndZHeaderNamesAfterLeadingCommentsAndBlankLines() {
        val script = TestcaseParser("""
            // Leading comment

            X Z // X and Z are port names here
            // Explain the next vector
            X Z // X and Z are signal values here
        """.trimIndent()).parse() as TestScript

        assertEquals(listOf("X", "Z"), script.portNames.names.map { it.name.value })
        val vector = assertIs<TestVectorNode>(script.children.single())
        assertEquals(listOf("X", "Z"), vector.values.map { it.toString() })
        assertEquals(5, vector.location.row)
    }

	@BeforeTest
	fun setUp() {
		AntaresTestRule.configure()
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.PREFIX
	}

	@Test
	fun shouldParseNameRow() {
		val parser = TestcaseParser("""
			A B 'O o'
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O o
		""".trimIndent())
	}

	@Test
	fun shouldParseTruthTable() {
		val parser = TestcaseParser("""
			A B O
			0 0 0
			0 1 1
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- 0
			-- 0
			-- 0
			- TestVector
			-- 0
			-- 1
			-- 1
		""".trimIndent())
	}

	@Test
	fun shouldSkipEmptyLines() {
		val parser = TestcaseParser("""
			A B O
			
			0 0 0
			
			0 1 0
			
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- 0
			-- 0
			-- 0
			- TestVector
			-- 0
			-- 1
			-- 0
		""".trimIndent())
	}

	@Test
	fun shouldParseDontCare() {
		val parser = TestcaseParser("""
			A B O
			0 0 X
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- 0
			-- 0
			-- X
		""".trimIndent())
	}

	@Test
	fun shouldParseUndefined() {
		val parser = TestcaseParser("""
			A B O
			0 Z z
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- 0
			-- Z
			-- Z
		""".trimIndent())
	}

	@Test
	fun shouldParseClocks() {
		val parser = TestcaseParser("""
			A B O
			^1 0 1
			^0 0 1
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- ^1
			-- 0
			-- 1
			- TestVector
			-- ^0
			-- 0
			-- 1
		""".trimIndent())
	}

	@Test
	fun shouldParseHexValues() {
		val parser = TestcaseParser("""
			A B O
			0xFF 0x0 0xA
		""".trimIndent())

		// Prefix is only added if digits are not distinct
		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- 0xFF
			-- 0
			-- A
		""".trimIndent())
	}

	@Test
	fun shouldParseBinaryValues() {
		val parser = TestcaseParser("""
			A B O
			0b11 0b0100 0b11111111
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,B,O
			- TestVector
			-- 0b11
			-- 0b100
			-- 0b11111111
		""".trimIndent())
	}

	@Test
	fun shouldParseBinaryUndefined() {
		val parser = TestcaseParser("""
			A O
			0bZ1 0b0Z0
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- A,O
			- TestVector
			-- 0bZ1
			-- 0bZ0
		""".trimIndent())
	}

	@Test
	fun shouldParseRunBlock() {
		val parser = TestcaseParser("""
			I O
			1 0
			run {
				0 1
				1 1
			}
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- I,O
			- TestVector
			-- 1
			-- 0
			- Run
			-- TestVector
			--- 0
			--- 1
			-- TestVector
			--- 1
			--- 1
		""".trimIndent())
	}

	@Test
	fun shouldParseInOutAsInput() {
		val parser = TestcaseParser("""
			I >IO O
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- I,>IO,O
		""".trimIndent())
	}

	@Test
	fun shouldParseInOutAsOutput() {
		val parser = TestcaseParser("""
			I <IO O
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- I,<IO,O
		""".trimIndent())
	}

	@Test
	fun shouldAllowXandZasPortNames() {
		val parser = TestcaseParser("""
			X X2 Z
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- X,X2,Z
		""".trimIndent())
	}

	@Test
	fun shouldParseNestedLoopsAndRunBlocks() {
		val parser = TestcaseParser("""
			I O
			loop a 0..0x3 {
				run {
					loop b 3..0b1 {
						(a) (b)
					}
				}
			}
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- I,O
			- Loop a 0..3
			-- Run
			--- Loop b 3..1
			---- TestVector
			----- a
			----- b
		""".trimIndent())
	}

	@Test
	fun shouldParseExpressionsWithOperatorPrecedence() {
		val parser = TestcaseParser("""
			I C O
			(1 | 2 ^ 3 & 4 << 5 + 6 * -~i) ^(i - 1 - 2) ((i | 1) * 2)
		""".trimIndent())

		assertAST(parser.parse(), """
			TestScript
			- I,C,O
			- TestVector
			-- (1 | (2 ^ (3 & (4 << (5 + (6 * -~i))))))
			-- ^((i - 1) - 2)
			-- ((i | 1) * 2)
		""".trimIndent())
	}

	@Test
	fun shouldRejectRunBlockInsideRunBlock() {
		val parser = TestcaseParser("""
			I O
			run {
				loop i 0..1 {
					run {
						0 0
					}
				}
			}
		""".trimIndent())

		assertFailsWith<SyntaxError> { parser.parse() }
	}

	@Test
	fun shouldRejectUnclosedLoop() {
		val parser = TestcaseParser("""
			I O
			loop i 0..1 {
				(i) 0
		""".trimIndent())

		assertFailsWith<SyntaxError> { parser.parse() }
	}
}
