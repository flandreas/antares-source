package io.antarescircuit.jabbah.io

import io.antarescircuit.jabbah.base.logger

/**
 * A [StorableCloner] implementation for the JVM target using the in-memory [XmlElement] tree
 * for cloning and pure-Kotlin [XmlParser]/[XmlTreeSerializer] for string serialization.
 */
actual object StorableCloner {

    private val LOG by logger(StorableCloner::class)

    actual fun serialize(storable: Storable): String {
        val tree = writeToTree(storable, GlobalIdentityCreator())
        return XmlTreeSerializer.serialize(tree)
    }

    actual fun deserialize(s: String): Storable {
        val xmlReader = TreeXmlReader(s)
        val reader = StoreXmlReader(xmlReader, IOModule.typeMap, ReferenceResolverImpl())
        return reader.readStorable()
    }

    actual fun <T : Storable> clone(storable: T): T =
        newClone(storable, GlobalIdentityCreator())

    actual fun <T : Storable> clonePreservingIdentities(storable: T): T =
        newClone(storable, GlobalIdentityCreator())

    actual fun <T : Storable> clone(
        storable: T,
        identityProvider: GlobalIdentityProvider,
        referenceResolver: ReferenceResolver
    ): T {
        try {
            val tree = writeToTree(storable, identityProvider)
            return readFromTree(tree, referenceResolver)
        } catch (x: Throwable) {
            LOG.error("Error while cloning Storable: ${x.message}")
            throw x
        }
    }

    actual fun <T : Storable> newClone(
        storable: T,
        identityProvider: GlobalIdentityProvider
    ): T {
        try {
            val tree = writeToTree(storable, identityProvider)
            return readFromTree(tree, ReferenceResolverImpl(identityProvider))
        } catch (x: Throwable) {
            LOG.error("Error while cloning Storable: ${x.message}")
            throw x
        }
    }

    private fun writeToTree(storable: Storable, identityProvider: GlobalIdentityProvider): XmlElement {
        val xmlWriter = TreeXmlWriter()
        val writer = StoreXmlWriter(xmlWriter, IOModule.typeMap, identityProvider)
        writer.writeStorable(storable)
        return xmlWriter.root
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Storable> readFromTree(tree: XmlElement, referenceResolver: ReferenceResolver): T {
        val xmlReader = TreeXmlReader(tree)
        val reader = StoreXmlReader(xmlReader, IOModule.typeMap, referenceResolver)
        return reader.readStorable() as T
    }
}
