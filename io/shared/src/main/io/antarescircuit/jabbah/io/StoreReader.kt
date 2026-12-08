package io.antarescircuit.jabbah.io

import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.geom.Point2D

/**
 * Reads [Storable]s from persistent store.
 */
interface StoreReader {

    fun requestResolution(requester: Storable, reference: Reference)

    fun hasAttribute(name: String): Boolean

    fun hasElement(name: String): Boolean

    /** Returns the distinctive names of all children of the current [Storable].*/
    fun getElementNames(): Set<String>

    fun <T: Storable> getStorable(id: Int): T

	/**
	 * Returns the global ID of a [Storable] that has already been read.
	 * Used for determining IDs when composing request of [requestResolution].
	 * Typically implemented by forwarding to this [StoreReader]'s [ReferenceResolver].
	 */
	fun getGlobalId(storable: Storable): Int

    /** Reads the toplevel [Storable].*/
    fun <T: Storable> readStorable(): T

    /**
     * Reads the next [Storable] with the specified name.
     * @param name the name of the [Storable].
     * @return the read [Storable]
     */
    fun <T: Storable> readStorable(name: String): T

	/**
	 * Reads the next [Storable] at the specified path of names.
	 *
	 * Example:
	 * <pre>
	 * <document _id='1'>
	 *     <children>
	 *         <a/>
	 *         <b/>
	 *     </children>
	 * </document>
     * </pre>
	 *
	 * Calling readStorable(listOf("children", "b")) reads only an instance of "b", but not "a".
	 */
	fun <T : Storable> readStorable(names: List<String>): T

    /**
     * Reads a group of [Storable]s with the specified name.
     * @param name the name of the [Storable] group.
     * @param afterReadCallback called after each read [Storable]
     * @return an [Iterator] over the read [Storable]s.
     */
    fun <T : Storable> readStorables(name: String, afterReadCallback: ((T) -> Unit)? = null): List<T>

    /**
     * Reads all named [Storable]s children of the [Storable] with the given name
     * and returns them as a [Map].
     */
    fun readMap(name: String): Map<String, Storable>

    /** Reads the next `int` attribute with the given name.*/
    fun readInt(name: String): Int

    /** Reads the next `double` attribute with the given name.*/
    fun readDouble(name: String): Double

    /** Reads the next [String] attribute with the given name.*/
    fun readString(name: String): String

    fun readOptionalString(name: String): String?

    /** Reads the next [Boolean] attribute with the given name.*/
    fun readBoolean(name: String): Boolean

    fun readOptionalBoolean(name: String): Boolean?

    /** Reads the next [Long] attribute with the given name.*/
    fun readLong(name: String): Long

    fun readULong(name: String): ULong

    /** Reads a list of [Point2D] from the attribute with the given name.*/
    fun readPoints(name: String): List<Point2D>

    /**
     * Reads a single [Point2D] from an element and its attribute with the specified name.
     * This method exists for reasons of backward compatibility with older versions in which [Point2D] was [Storable],
     * which is not desired any more due to layering constraints.
     */
    fun readPoints(outerElem: String, innerElem: String, attribute: String): List<Point2D>

    /**
     * Reads a single [Point2D] from an element with the specified name.
     * This method exists for reasons of backward compatibility with older versions in which [Point2D] was [Storable],
     * which is not desired any more due to layering constraints.
     */
    fun readPoint(name: String): Point2D

    /** Reads a list of [Int] with the specified attribute name.*/
    fun readIntegers(name: String): List<Int>

	fun readUuids(name: String): Set<UUID>

    /** Reads the current element's content as text.*/
    fun readText(name: String): String
}