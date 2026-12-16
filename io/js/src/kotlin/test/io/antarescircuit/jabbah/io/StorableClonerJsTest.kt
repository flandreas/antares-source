package io.antarescircuit.jabbah.io

import io.antarescircuit.jabbah.io.module.IOModuleJs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StorableClonerJsTest {

    @BeforeTest
    fun setup() {
        IOModuleJs.require()
        IOModule.typeMap.register("cloneContainer", CloneContainer::class)
        IOModule.typeMap.register("cloneItem", CloneItem::class)
    }

    @Test
    fun shouldCloneViaTreePreservingReferencesAndIdentities() {
        val target = CloneItem("target")
        val referrer = CloneItem("referrer", ref = target)
        val container = CloneContainer(mutableListOf(referrer, target))

        val cloned = StorableCloner.clone(container)

        assertNotSame(container, cloned)
        assertEquals(2, cloned.items.size)
        val clonedReferrer = cloned.items[0]
        val clonedTarget = cloned.items[1]
        assertNotSame(referrer, clonedReferrer)
        assertNotSame(target, clonedTarget)
        assertEquals("referrer", clonedReferrer.name)
        assertEquals("target", clonedTarget.name)
        assertSame(clonedTarget, clonedReferrer.ref)
    }

    @Test
    fun shouldResolveExternalReferenceThroughIdentityProviderInNewClone() {
        val external = CloneItem("external")
        val referrer = CloneItem("referrer", ref = external)
        val identityProvider = GlobalIdentityCreator()
        identityProvider.provideIdentity(external)

        val cloned = StorableCloner.newClone(referrer, identityProvider)

        assertNotSame(referrer, cloned)
        assertSame(external, cloned.ref)
    }

    @Test
    fun shouldSerializeAndDeserializeUsingPureKotlinXml() {
        val target = CloneItem("a & b < 'c'\nline2")
        val referrer = CloneItem("ref", ref = target)
        val container = CloneContainer(mutableListOf(referrer, target))

        val xml = StorableCloner.serialize(container)
        assertTrue(xml.startsWith("<?xml version='1.0' encoding='UTF-8'?>\r\n"))
        assertTrue(xml.contains("name='a &amp; b &lt; &apos;c&apos;\nline2'"))

        val deserialized = StorableCloner.deserialize(xml) as CloneContainer
        assertEquals(2, deserialized.items.size)
        assertEquals("a & b < 'c'\nline2", deserialized.items[1].name)
        assertSame(deserialized.items[1], deserialized.items[0].ref)
    }

    class CloneContainer(val items: MutableList<CloneItem> = mutableListOf()) : AbstractStorable() {
        override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {}

        override fun write(writer: StoreWriter) {
            writer.writeStorables("items", items.iterator())
        }

        override fun read(reader: StoreReader) {
            items.clear()
            items.addAll(reader.readStorables("items"))
        }
    }

    class CloneItem(var name: String = "", var ref: CloneItem? = null) : AbstractStorable() {
        override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
            if (reference.name == "ref") {
                ref = referenceResolver.getStorable(reference.referenceId)
            }
        }

        override fun write(writer: StoreWriter) {
            writer.writeString("name", name)
            ref?.let { writer.writeInt("ref", writer.provideIdentity(it)) }
        }

        override fun read(reader: StoreReader) {
            name = reader.readString("name")
            if (reader.hasAttribute("ref")) {
                reader.requestResolution(this, Reference("ref", reader.readInt("ref")))
            }
        }
    }
}
