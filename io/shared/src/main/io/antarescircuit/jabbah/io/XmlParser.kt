package io.antarescircuit.jabbah.io

/**
 * Pure-Kotlin, DOM-free XML parser that builds an [XmlElement] tree directly from a [String].
 *
 * Preserves raw whitespace (including tabs, LF, and CR) in attribute values to match Electric XML
 * behavior for multi-line attributes such as scripts and test vectors. Handles XML declarations,
 * comments, CDATA sections, processing instructions, DOCTYPE declarations, the 5 standard XML
 * named entities, and decimal/hex numeric character references.
 */
object XmlParser {

    fun parse(xml: String): XmlElement = Parser(xml).parseDocument()

    private class Parser(private val xml: String) {

        private val len = xml.length
        private var pos = if (len > 0 && xml[0] == '\uFEFF') 1 else 0

        fun parseDocument(): XmlElement {
            var root: XmlElement? = null
            while (pos < len) {
                skipWhitespace()
                if (pos >= len) break
                if (xml[pos] != '<') {
                    throw IllegalArgumentException("Expected '<' at position $pos")
                }
                if (pos + 1 >= len) {
                    throw IllegalArgumentException("Unexpected end of XML after '<'")
                }
                when (xml[pos + 1]) {
                    '?' -> skipProcessingInstruction()
                    '!' -> when {
                        xml.startsWith("<!--", pos) -> skipComment()
                        xml.startsWith("<!DOCTYPE", pos, ignoreCase = true) -> skipDoctype()
                        else -> throw IllegalArgumentException("Unexpected markup in prolog at position $pos")
                    }
                    '/' -> throw IllegalArgumentException("Unexpected closing tag before root element at position $pos")
                    else -> {
                        val stack = ArrayList<XmlElement>(16)
                        root = parseStartTag(stack)
                        if (stack.isNotEmpty()) {
                            parseElementBodies(stack)
                        }
                        break
                    }
                }
            }
            return root ?: throw IllegalArgumentException("Empty XML document")
        }

        /**
         * Parses a start or self-closing tag starting at [pos] (which must point to '<').
         * Pushes the element onto [stack] only if it is NOT self-closing.
         */
        private fun parseStartTag(stack: ArrayList<XmlElement>): XmlElement {
            pos++ // skip '<'
            val nameStart = pos
            while (pos < len) {
                val c = xml[pos]
                if (isNameTerminator(c)) break
                pos++
            }
            if (pos == nameStart) {
                throw IllegalArgumentException("Empty element name at position $nameStart")
            }
            val element = XmlElement(xml.substring(nameStart, pos))

            while (true) {
                skipWhitespace()
                if (pos >= len) {
                    throw IllegalArgumentException("Unterminated start tag '<${element.name}'")
                }
                val c = xml[pos]
                if (c == '>') {
                    pos++
                    stack.add(element)
                    return element
                }
                if (c == '/') {
                    if (pos + 1 >= len || xml[pos + 1] != '>') {
                        throw IllegalArgumentException("Expected '/>' in tag '<${element.name}>' at position $pos")
                    }
                    pos += 2
                    return element
                }

                // Parse attribute name
                val attrStart = pos
                while (pos < len) {
                    val ac = xml[pos]
                    if (isNameTerminator(ac)) break
                    pos++
                }
                if (pos == attrStart) {
                    throw IllegalArgumentException("Invalid character '${xml[pos]}' in tag '<${element.name}>' at position $pos")
                }
                val attrName = xml.substring(attrStart, pos)

                skipWhitespace()
                if (pos >= len || xml[pos] != '=') {
                    throw IllegalArgumentException("Expected '=' after attribute '$attrName' at position $pos")
                }
                pos++ // skip '='

                skipWhitespace()
                if (pos >= len) {
                    throw IllegalArgumentException("Expected quoted value for attribute '$attrName'")
                }
                val quote = xml[pos]
                if (quote != '\'' && quote != '"') {
                    throw IllegalArgumentException("Expected quote for attribute '$attrName' at position $pos")
                }
                pos++ // skip opening quote

                val valStart = pos
                var hasAmp = false
                while (pos < len) {
                    val vc = xml[pos]
                    if (vc == quote) break
                    if (vc == '&') hasAmp = true
                    pos++
                }
                if (pos >= len) {
                    throw IllegalArgumentException("Unterminated value for attribute '$attrName'")
                }
                val valEnd = pos
                pos++ // skip closing quote

                val attrValue = if (hasAmp) {
                    decodeEntities(xml, valStart, valEnd)
                } else {
                    xml.substring(valStart, valEnd)
                }
                element.setAttribute(attrName, attrValue)
            }
        }

        private fun parseElementBodies(stack: ArrayList<XmlElement>) {
            while (stack.isNotEmpty()) {
                if (pos >= len) {
                    throw IllegalArgumentException("Unexpected end of XML: unclosed element '<${stack[stack.lastIndex].name}>'")
                }
                val current = stack[stack.lastIndex]
                if (xml[pos] == '<') {
                    if (pos + 1 >= len) {
                        throw IllegalArgumentException("Unexpected end of XML after '<'")
                    }
                    when (xml[pos + 1]) {
                        '/' -> {
                            pos += 2 // skip "</"
                            val closeStart = pos
                            while (pos < len && !isNameTerminator(xml[pos])) {
                                pos++
                            }
                            val closeName = xml.substring(closeStart, pos)
                            skipWhitespace()
                            if (pos >= len || xml[pos] != '>') {
                                throw IllegalArgumentException("Unterminated closing tag '</$closeName'")
                            }
                            pos++ // skip '>'
                            if (closeName != current.name) {
                                throw IllegalArgumentException("Mismatched closing tag: expected '</${current.name}>', got '</$closeName>'")
                            }
                            stack.removeAt(stack.lastIndex)
                        }
                        '!' -> when {
                            xml.startsWith("<!--", pos) -> skipComment()
                            xml.startsWith("<![CDATA[", pos) -> {
                                val cdataStart = pos + 9
                                val cdataEnd = xml.indexOf("]]>", cdataStart)
                                if (cdataEnd < 0) {
                                    throw IllegalArgumentException("Unterminated CDATA section at position $pos")
                                }
                                appendText(current, xml.substring(cdataStart, cdataEnd))
                                pos = cdataEnd + 3
                            }
                            else -> throw IllegalArgumentException("Unexpected markup at position $pos")
                        }
                        '?' -> skipProcessingInstruction()
                        else -> {
                            val child = parseStartTag(stack)
                            current.addChild(child)
                        }
                    }
                } else {
                    val textStart = pos
                    var allWhitespace = true
                    var hasAmp = false
                    while (pos < len) {
                        val c = xml[pos]
                        if (c == '<') break
                        if (allWhitespace && !isXmlWhitespace(c)) {
                            allWhitespace = false
                        }
                        if (c == '&') hasAmp = true
                        pos++
                    }
                    if (!allWhitespace) {
                        val text = if (hasAmp) {
                            decodeEntities(xml, textStart, pos)
                        } else {
                            xml.substring(textStart, pos)
                        }
                        appendText(current, text)
                    } else if (current.text != null || shouldKeepWhitespaceText(current)) {
                        appendText(current, xml.substring(textStart, pos))
                    }
                }
            }
        }

        /**
         * Avoids allocating indentation whitespace between child elements, while preserving
         * whitespace-only text inside leaf elements (e.g. `<text>\n\n</text>`) or right before CDATA.
         */
        private fun shouldKeepWhitespaceText(current: XmlElement): Boolean {
            if (current.hasChildren || pos + 1 >= len) return false
            val next = xml[pos + 1]
            return next == '/' || (next == '!' && xml.startsWith("<![CDATA[", pos))
        }

        private fun appendText(element: XmlElement, segment: String) {
            val existing = element.text
            element.text = if (existing == null) segment else existing + segment
        }

        private fun skipWhitespace() {
            while (pos < len && isXmlWhitespace(xml[pos])) {
                pos++
            }
        }

        private fun skipComment() {
            val end = xml.indexOf("-->", pos + 4)
            if (end < 0) {
                throw IllegalArgumentException("Unterminated XML comment at position $pos")
            }
            pos = end + 3
        }

        private fun skipProcessingInstruction() {
            val end = xml.indexOf("?>", pos + 2)
            if (end < 0) {
                throw IllegalArgumentException("Unterminated processing instruction at position $pos")
            }
            pos = end + 2
        }

        private fun skipDoctype() {
            pos += 9 // after "<!DOCTYPE"
            var depth = 0
            var quote = '\u0000'
            while (pos < len) {
                val c = xml[pos]
                if (quote != '\u0000') {
                    if (c == quote) quote = '\u0000'
                } else {
                    when (c) {
                        '\'', '"' -> quote = c
                        '[' -> depth++
                        ']' -> if (depth > 0) depth--
                        '>' -> if (depth == 0) {
                            pos++
                            return
                        }
                    }
                }
                pos++
            }
            throw IllegalArgumentException("Unterminated DOCTYPE declaration")
        }
    }

    internal fun decodeEntities(xml: String, start: Int, end: Int): String {
        val sb = StringBuilder(end - start)
        var i = start
        while (i < end) {
            val amp = indexOfChar(xml, '&', i, end)
            if (amp < 0) {
                sb.append(xml, i, end)
                break
            }
            if (amp > i) {
                sb.append(xml, i, amp)
            }
            val semi = indexOfChar(xml, ';', amp + 1, minOf(end, amp + 16))
            if (semi > amp + 1) {
                val decoded = tryDecodeEntity(xml, amp + 1, semi, sb)
                if (decoded) {
                    i = semi + 1
                    continue
                }
            }
            sb.append('&')
            i = amp + 1
        }
        return sb.toString()
    }

    private fun tryDecodeEntity(xml: String, start: Int, end: Int, sb: StringBuilder): Boolean {
        val entityLen = end - start
        if (xml[start] == '#') {
            if (entityLen < 2) return false
            val codePoint = if (xml[start + 1] == 'x' || xml[start + 1] == 'X') {
                parseHexCodePoint(xml, start + 2, end)
            } else {
                parseDecimalCodePoint(xml, start + 1, end)
            }
            if (codePoint < 0 || codePoint > 0x10FFFF) return false
            appendCodePoint(sb, codePoint)
            return true
        }
        val ch = when (entityLen) {
            2 -> when {
                xml[start] == 'l' && xml[start + 1] == 't' -> '<'
                xml[start] == 'g' && xml[start + 1] == 't' -> '>'
                else -> return false
            }
            3 -> if (xml[start] == 'a' && xml[start + 1] == 'm' && xml[start + 2] == 'p') '&' else return false
            4 -> when {
                xml[start] == 'a' && xml[start + 1] == 'p' && xml[start + 2] == 'o' && xml[start + 3] == 's' -> '\''
                xml[start] == 'q' && xml[start + 1] == 'u' && xml[start + 2] == 'o' && xml[start + 3] == 't' -> '"'
                else -> return false
            }
            else -> return false
        }
        sb.append(ch)
        return true
    }

    private fun parseDecimalCodePoint(xml: String, start: Int, end: Int): Int {
        if (start >= end) return -1
        var value = 0
        for (i in start until end) {
            val d = xml[i] - '0'
            if (d !in 0..9) return -1
            value = value * 10 + d
            if (value > 0x10FFFF) return -1
        }
        return value
    }

    private fun parseHexCodePoint(xml: String, start: Int, end: Int): Int {
        if (start >= end) return -1
        var value = 0
        for (i in start until end) {
            val c = xml[i]
            val d = when (c) {
                in '0'..'9' -> c - '0'
                in 'a'..'f' -> c - 'a' + 10
                in 'A'..'F' -> c - 'A' + 10
                else -> return -1
            }
            value = (value shl 4) + d
            if (value > 0x10FFFF) return -1
        }
        return value
    }

    private fun appendCodePoint(sb: StringBuilder, codePoint: Int) {
        if (codePoint <= 0xFFFF) {
            sb.append(codePoint.toChar())
        } else {
            val cp = codePoint - 0x10000
            sb.append((0xD800 + (cp ushr 10)).toChar())
            sb.append((0xDC00 + (cp and 0x3FF)).toChar())
        }
    }

    private fun indexOfChar(s: String, ch: Char, start: Int, end: Int): Int {
        for (i in start until end) {
            if (s[i] == ch) return i
        }
        return -1
    }

    private fun isXmlWhitespace(c: Char): Boolean =
        c == ' ' || c == '\n' || c == '\r' || c == '\t'

    private fun isNameTerminator(c: Char): Boolean =
        c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '>' || c == '/' || c == '='
}
