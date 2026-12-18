package io.antarescircuit.jabbah.base.text

import kotlin.test.Test
import kotlin.test.assertEquals

class PropertiesFileParserTest {

	@Test
	fun shouldParseMultipleProperties() {
		val text = """
			name1 = value1
			name2 = value2 with whitespace
		""".trimIndent()

		val properties = PropertiesFileParser.parse(text)

		assertEquals(2, properties.size)
		assertEquals("value1", properties["name1"])
		assertEquals("value2 with whitespace", properties["name2"])
	}

	@Test
	fun shouldParseValueWithNewline() {
		val text = """
			name = value1\nTest
		""".trimIndent()

		val properties = PropertiesFileParser.parse(text)

		assertEquals(1, properties.size)
		assertEquals("value1\nTest", properties["name"])
	}

	@Test
	fun shouldSkipCommentLines() {
		val text = """
			name1 = value1
			# Comment
			name2 = value2
		""".trimIndent()

		val properties = PropertiesFileParser.parse(text)

		assertEquals(2, properties.size)
		assertEquals("value1", properties["name1"])
		assertEquals("value2", properties["name2"])
	}

	@Test
	fun shouldIgnoreEmptyLines() {
		val text = """
			name1 = value1
			
			name2 = value2
		""".trimIndent()

		val properties = PropertiesFileParser.parse(text)

		assertEquals(2, properties.size)
		assertEquals("value1", properties["name1"])
		assertEquals("value2", properties["name2"])
	}

	@Test
	fun shouldParseValueSpanningMultipleLines() {
		val text = """
			name = line1,\
				line2
		""".trimIndent()

		val properties = PropertiesFileParser.parse(text)

		assertEquals(1, properties.size)
		assertEquals("line1,line2", properties["name"])
	}

	@Test
	fun shouldSplitAtFirstSeparatorOnly() {
		val properties = PropertiesFileParser.parse("desc = With CS = 1 the RAM is selected\nkey2:a:b\nkey3 value3")

		assertEquals("With CS = 1 the RAM is selected", properties["desc"])
		assertEquals("a:b", properties["key2"])
		assertEquals("value3", properties["key3"])
	}

	@Test
	fun shouldUnescapeLikeJavaProperties() {
		val text = """
			name = Input\\/Output
			cr = CR (\\r)
			unicode = \u00e4\t!
			a\=b = escaped separator
			ends = backslash\\
			next = value
		""".trimIndent()

		val properties = PropertiesFileParser.parse(text)

		assertEquals("Input\\/Output", properties["name"])
		assertEquals("CR (\\r)", properties["cr"])
		assertEquals("\u00e4\t!", properties["unicode"])
		assertEquals("escaped separator", properties["a=b"])
		// An even number of trailing backslashes doesn't continue the line
		assertEquals("backslash\\", properties["ends"])
		assertEquals("value", properties["next"])
	}
}
