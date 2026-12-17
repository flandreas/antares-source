package io.antarescircuit.jabbah.io

/**
 * An [XmlWriter] that builds an in-memory [XmlElement] tree without touching a platform DOM or serializing text.
 *
 * @property onFlush optional callback invoked with the root [XmlElement] when [flush] is called.
 */
class TreeXmlWriter(
    private val onFlush: ((XmlElement) -> Unit)? = null,
) : XmlWriter {

    private val stack = ArrayList<XmlElement>(16)
    private var rootElement: XmlElement? = null

    val root: XmlElement
        get() = rootElement ?: throw IllegalStateException("No root element has been written")

    override fun isRoot(): Boolean = stack.isEmpty()

    override fun addElementAndDescend(name: String) {
        val element = XmlElement(name)
        if (stack.isEmpty()) {
            rootElement = element
        } else {
            stack[stack.lastIndex].addChild(element)
        }
        stack.add(element)
    }

    override fun ascend() {
        stack.removeAt(stack.lastIndex)
    }

    override fun flush() {
        val root = rootElement ?: return
        onFlush?.invoke(root)
    }

    override fun setAttributeValue(name: String, value: String) {
        stack[stack.lastIndex].setAttribute(name, value)
    }

    override fun setText(name: String, text: String) {
        val child = XmlElement(name)
        child.text = text
        stack[stack.lastIndex].addChild(child)
    }
}
