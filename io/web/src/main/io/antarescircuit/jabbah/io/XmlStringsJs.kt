package io.antarescircuit.jabbah.io

actual object XmlStrings {

    actual fun write(block: (XmlWriter) -> Unit): String {
        var xml = ""
        block(TreeXmlWriter { xml = XmlTreeSerializer.serialize(it) })
        return xml
    }

    actual fun reader(xml: String): XmlReader = TreeXmlReader(xml)
}
