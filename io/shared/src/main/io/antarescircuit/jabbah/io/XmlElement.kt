package io.antarescircuit.jabbah.io

/**
 * Lightweight in-memory XML element node with ordered attributes, child elements, and optional text content.
 *
 * Attributes are stored as alternating name/value pairs in a flat list to minimize allocations while preserving
 * insertion order; re-setting an existing attribute updates its value in place.
 */
class XmlElement(val name: String) {

    private var attrs: ArrayList<String>? = null
    private var childList: ArrayList<XmlElement>? = null

    var text: String? = null

    val attributeCount: Int
        get() = (attrs?.size ?: 0) ushr 1

    val childCount: Int
        get() = childList?.size ?: 0

    val hasChildren: Boolean
        get() = childList != null && childList!!.isNotEmpty()

    fun attributeNameAt(index: Int): String = attrs!![index shl 1]

    fun attributeValueAt(index: Int): String = attrs!![(index shl 1) + 1]

    fun setAttribute(name: String, value: String) {
        var list = attrs
        if (list == null) {
            list = ArrayList(8)
            attrs = list
        } else {
            var i = 0
            val size = list.size
            while (i < size) {
                if (list[i] == name) {
                    list[i + 1] = value
                    return
                }
                i += 2
            }
        }
        list.add(name)
        list.add(value)
    }

    fun getAttribute(name: String): String? {
        val list = attrs ?: return null
        var i = 0
        val size = list.size
        while (i < size) {
            if (list[i] == name) {
                return list[i + 1]
            }
            i += 2
        }
        return null
    }

    fun hasAttribute(name: String): Boolean = getAttribute(name) != null

    fun addChild(child: XmlElement): XmlElement {
        var list = childList
        if (list == null) {
            list = ArrayList(4)
            childList = list
        }
        list.add(child)
        return child
    }

    fun childAt(index: Int): XmlElement = childList!![index]

    /** Returns the first direct child element whose name matches [name] case-insensitively, or `null`. */
    fun findChild(name: String): XmlElement? {
        val list = childList ?: return null
        for (i in 0 until list.size) {
            val child = list[i]
            val childName = child.name
            if (childName == name || childName.equals(name, ignoreCase = true)) {
                return child
            }
        }
        return null
    }

    /** Returns the distinct names of direct child elements in document order. */
    fun childElementNames(): Set<String> {
        val list = childList ?: return emptySet()
        val names = LinkedHashSet<String>(list.size)
        for (i in 0 until list.size) {
            names.add(list[i].name)
        }
        return names
    }
}
