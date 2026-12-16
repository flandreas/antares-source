package io.antarescircuit.jabbah.io

/**
 * Serializes an [XmlElement] tree to a UTF-8 XML string matching the desktop Electric XML output format:
 * `<?xml version='1.0' encoding='UTF-8'?>` declaration, CRLF line endings, 2-space indentation,
 * single-quoted attributes in insertion order, 5-entity escaping, raw control characters preserved,
 * and no trailing newline after the root element.
 */
object XmlTreeSerializer {

    private const val XML_DECLARATION = "<?xml version='1.0' encoding='UTF-8'?>\r\n"

    private val INDENTS = Array(17) { depth -> "  ".repeat(depth) }

    fun serialize(root: XmlElement): String {
        val sb = StringBuilder(256)
        sb.append(XML_DECLARATION)
        writeElement(sb, root, 0)
        return sb.toString()
    }

    private fun writeElement(sb: StringBuilder, element: XmlElement, depth: Int) {
        appendIndent(sb, depth)
        sb.append('<').append(element.name)

        val attrCount = element.attributeCount
        for (i in 0 until attrCount) {
            sb.append(' ').append(element.attributeNameAt(i)).append("='")
            appendEscaped(sb, element.attributeValueAt(i))
            sb.append('\'')
        }

        if (element.hasChildren) {
            sb.append(">\r\n")
            val count = element.childCount
            for (i in 0 until count) {
                writeElement(sb, element.childAt(i), depth + 1)
                sb.append("\r\n")
            }
            appendIndent(sb, depth)
            sb.append("</").append(element.name).append('>')
        } else {
            val text = element.text
            if (text != null && text.isNotEmpty()) {
                sb.append('>')
                appendEscaped(sb, text)
                sb.append("</").append(element.name).append('>')
            } else {
                sb.append("/>")
            }
        }
    }

    private fun appendIndent(sb: StringBuilder, depth: Int) {
        if (depth < INDENTS.size) {
            sb.append(INDENTS[depth])
        } else {
            repeat(depth) { sb.append("  ") }
        }
    }

    private fun appendEscaped(sb: StringBuilder, value: String) {
        var start = 0
        val len = value.length
        for (i in 0 until len) {
            val replacement = when (value[i]) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '\'' -> "&apos;"
                '"' -> "&quot;"
                else -> continue
            }
            if (i > start) {
                sb.append(value, start, i)
            }
            sb.append(replacement)
            start = i + 1
        }
        if (start == 0) {
            sb.append(value)
        } else if (start < len) {
            sb.append(value, start, len)
        }
    }
}
