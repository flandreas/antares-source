package io.antarescircuit.jabbah.io

/**
 * An [XmlReader] that traverses an in-memory [XmlElement] tree.
 *
 * Child lookup by name is case-insensitive, [descend] by index is 1-based over element children,
 * and [getText] returns the trimmed text content of the matching child element.
 */
class TreeXmlReader(root: XmlElement) : XmlReader {

    constructor(xml: String) : this(XmlParser.parse(xml))

    private val stack = ArrayList<XmlElement>(16)

    init {
        stack.add(root)
    }

    private val current: XmlElement
        get() = stack[stack.lastIndex]

    override fun getName(): String = current.name

    override fun getAttributeValue(name: String): String =
        current.getAttribute(name)
            ?: throw IllegalArgumentException("mandatory attribute '$name' not found")

    override fun hasAttribute(name: String): Boolean =
        current.hasAttribute(name)

    override fun hasElement(name: String): Boolean =
        current.findChild(name) != null

    override fun getElementsCount(): Int = current.childCount

    override fun getElementNames(): Set<String> = current.childElementNames()

    override fun descend(name: String) {
        val child = current.findChild(name)
            ?: throw NoSuchElementException("child element '$name' not found in '${current.name}'")
        stack.add(child)
    }

    override fun descend(index: Int) {
        stack.add(current.childAt(index - 1))
    }

    override fun ascend() {
        stack.removeAt(stack.lastIndex)
    }

    override fun getText(name: String): String {
        val child = current.findChild(name)
            ?: throw NoSuchElementException("child element '$name' not found in '${current.name}'")
        return (child.text ?: "").trim()
    }
}
