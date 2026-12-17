package io.antarescircuit.jabbah.io

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TreeXmlTest {

    @Test
    fun shouldReadElementNameAndDistinctChildNamesInDocumentOrder() {
        val reader = TreeXmlReader(
            """
            <content>
                <antares.model.gate.defaultPropagationDelay>
                    <string content='20'/>
                </antares.model.gate.defaultPropagationDelay>
                <antares.model.undefinedInputBehaviour>
                    <string content='readAs0'/>
                </antares.model.undefinedInputBehaviour>
                <antares.model.gate.defaultPropagationDelay>
                    <string content='30'/>
                </antares.model.gate.defaultPropagationDelay>
                <io.antarescircuit.antares.model.input.Switch.defaultPropDelay>
                    <string content='1000'/>
                </io.antarescircuit.antares.model.input.Switch.defaultPropDelay>
            </content>
            """.trimIndent(),
        )

        assertEquals("content", reader.getName())
        assertEquals(4, reader.getElementsCount())
        assertEquals(
            listOf(
                "antares.model.gate.defaultPropagationDelay",
                "antares.model.undefinedInputBehaviour",
                "io.antarescircuit.antares.model.input.Switch.defaultPropDelay",
            ),
            reader.getElementNames().toList(),
        )
    }

    @Test
    fun shouldMatchDomXmlReaderCaseInsensitiveLookupAndOneBasedDescend() {
        val reader = TreeXmlReader(
            """
            <Root>
                <!-- ignored comment -->
                <FirstChild attr='one'/>
                <SecondChild attr='two'>
                    <TextNode>
                        hello world
                    </TextNode>
                </SecondChild>
            </Root>
            """.trimIndent(),
        )

        assertTrue(reader.hasElement("firstchild"))
        assertTrue(reader.hasElement("FIRSTCHILD"))
        assertFalse(reader.hasElement("missing"))

        reader.descend("firstchild")
        assertEquals("FirstChild", reader.getName())
        assertEquals("one", reader.getAttributeValue("attr"))
        reader.ascend()

        reader.descend(2)
        assertEquals("SecondChild", reader.getName())
        assertEquals("two", reader.getAttributeValue("attr"))
        assertEquals("hello world", reader.getText("textnode"))
        reader.ascend()

        assertEquals("Root", reader.getName())
    }

    @Test
    fun shouldThrowOnMissingMandatoryAttribute() {
        val reader = TreeXmlReader("<elem a='1'/>")
        assertTrue(reader.hasAttribute("a"))
        assertFalse(reader.hasAttribute("b"))
        assertFailsWith<IllegalArgumentException> {
            reader.getAttributeValue("b")
        }
    }

    @Test
    fun shouldPreserveRawWhitespaceInAttributes() {
        val reader = TreeXmlReader(
            "<testcase testVectors='A\tB\n0\t1\r\n2\t3' name=\"x\ny\"><!-- a\n'b --></testcase>",
        )

        assertEquals("A\tB\n0\t1\r\n2\t3", reader.getAttributeValue("testVectors"))
        assertEquals("x\ny", reader.getAttributeValue("name"))
    }

    @Test
    fun shouldDecodeNamedAndNumericEntitiesInAttributesAndText() {
        val reader = TreeXmlReader(
            """
            <?xml version='1.0' encoding='UTF-8'?>
            <root a='&amp;&lt;&gt;&apos;&quot;' b="&#65;&#x42;&#X43;&#10;&#9;&#x1F600;">
                <msg>1 &lt; 2 &amp; 3 &gt; 0 &apos;ok&apos; &quot;yes&quot; &#65;&#x21;</msg>
            </root>
            """.trimIndent(),
        )

        assertEquals("&<>'\"", reader.getAttributeValue("a"))
        assertEquals("ABC\n\t\uD83D\uDE00", reader.getAttributeValue("b"))
        assertEquals("1 < 2 & 3 > 0 'ok' \"yes\" A!", reader.getText("msg"))
    }

    @Test
    fun shouldHandleCdataCommentsProcessingInstructionsBomAndDoctype() {
        val xml = "\uFEFF" +
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
            "<!-- prolog comment -->\n" +
            "<?custom-pi data='ignored'?>\n" +
            "<!DOCTYPE doc [ <!ELEMENT doc ANY> ]>\n" +
            "<doc>\n" +
            "  <text>before<!-- mid --><![CDATA[ <raw & 'quoted'> ]]><?pi x?>after</text>\n" +
            "</doc>"

        val reader = TreeXmlReader(xml)
        assertEquals("doc", reader.getName())
        assertEquals("before <raw & 'quoted'> after", reader.getText("text"))
    }

    @Test
    fun shouldRejectMalformedXml() {
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("") }
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("   ") }
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("<a><b></a>") }
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("<a>") }
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("<a attr='unterminated/>") }
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("<a><!-- unterminated</a>") }
        assertFailsWith<IllegalArgumentException> { XmlParser.parse("<a><![CDATA[unterminated</a>") }
    }

    @Test
    fun shouldSerializeMatchingElectricXmlFormat() {
        val writer = TreeXmlWriter()
        writer.addElementAndDescend("root")
        writer.setAttributeValue("first", "1")
        writer.setAttributeValue("second", "a & b < 'c' > \"d\"")
        // Overwriting an existing attribute must keep its original position
        writer.setAttributeValue("first", "1-updated")
        writer.setAttributeValue("multiline", "line1\n\tline2")
        writer.addElementAndDescend("empty")
        writer.setAttributeValue("k", "v")
        writer.ascend()
        writer.setText("text", "\n# Heading\nBody & <tag>\n")
        writer.ascend()
        writer.flush()

        val expected = "<?xml version='1.0' encoding='UTF-8'?>\r\n" +
            "<root first='1-updated' second='a &amp; b &lt; &apos;c&apos; &gt; &quot;d&quot;' multiline='line1\n\tline2'>\r\n" +
            "  <empty k='v'/>\r\n" +
            "  <text>\n# Heading\nBody &amp; &lt;tag&gt;\n</text>\r\n" +
            "</root>"

        val serialized = XmlTreeSerializer.serialize(writer.root)
        assertEquals(expected, serialized)

        // Round-trip through parser
        val parsed = TreeXmlReader(serialized)
        assertEquals("1-updated", parsed.getAttributeValue("first"))
        assertEquals("a & b < 'c' > \"d\"", parsed.getAttributeValue("second"))
        assertEquals("line1\n\tline2", parsed.getAttributeValue("multiline"))
        assertEquals("# Heading\nBody & <tag>", parsed.getText("text"))
    }

    @Test
    fun shouldRoundTripEmptyAndMultilineTextThroughStoreXml() {
        val typeMap = TypeMapImpl()
        typeMap.register("doc", TextHolder::class) { TextHolder() }

        for (content in listOf("", "Hello", "# Title\n\nLine 2 & <tag> 'q' \"dq\"")) {
            val writer = TreeXmlWriter()
            StoreXmlWriter(writer, typeMap, GlobalIdentityCreator()).writeStorable(TextHolder(content))

            // Direct tree clone (no serialization)
            val fromTree = StoreXmlReader(TreeXmlReader(writer.root), typeMap, ReferenceResolverImpl())
                .readStorable<TextHolder>()
            assertEquals(content, fromTree.content)

            // Serialized round-trip
            val xml = XmlTreeSerializer.serialize(writer.root)
            val fromXml = StoreXmlReader(TreeXmlReader(xml), typeMap, ReferenceResolverImpl())
                .readStorable<TextHolder>()
            assertEquals(content, fromXml.content)
        }
    }

    class TextHolder(var content: String = "") : AbstractStorable() {
        override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {}

        override fun write(writer: StoreWriter) {
            writer.writeText("text", content)
        }

        override fun read(reader: StoreReader) {
            content = reader.readText("text")
        }
    }
}
