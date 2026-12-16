package io.antarescircuit.antares.filebased

import io.antarescircuit.jabbah.graph.model.Document
import io.antarescircuit.jabbah.graph.model.DocumentType
import io.antarescircuit.jabbah.io.ElectricXmlReader
import io.antarescircuit.jabbah.io.ElectricXmlWriter
import io.antarescircuit.jabbah.io.Storable
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.io.StoreXmlWriter
import io.antarescircuit.jabbah.io.TreeXmlReader
import io.antarescircuit.jabbah.io.TreeXmlWriter
import io.antarescircuit.jabbah.io.XmlTreeSerializer
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Verifies that [TreeXmlReader] / [io.antarescircuit.jabbah.io.XmlParser] and
 * [TreeXmlWriter] / [XmlTreeSerializer] are byte-for-byte compatible with the desktop
 * [ElectricXmlReader] / [ElectricXmlWriter] across all standard libraries and sample projects.
 */
class TreeXmlCompatibilityTest : AbstractFileBasedTest() {

    private fun collectAllPersistentXmlFiles(): List<File> {
        val sampleFiles = File("samples/projects").walk()
            .filter { it.isFile && (it.extension == "cir" || it.extension == "xml") }
        val systemLibraryFiles = File("jvm/rsc/libraries").walk()
            .filter { it.isFile && (it.extension == "cir" || it.extension == "xml") }
        val firstCircuit = sequenceOf(File("jvm/rsc/my-first-circuit.cir")).filter { it.isFile }
        return (sampleFiles + systemLibraryFiles + firstCircuit).sorted().toList()
    }

    private fun writeElectric(storable: Storable): String {
        val out = ByteArrayOutputStream()
        StoreXmlWriter(ElectricXmlWriter(out)).writeStorable(storable)
        return out.toString(Charsets.UTF_8)
    }

    private fun writeTree(storable: Storable): String {
        val writer = TreeXmlWriter()
        StoreXmlWriter(writer).writeStorable(storable)
        return XmlTreeSerializer.serialize(writer.root)
    }

    @Test
    fun shouldMatchElectricXmlReaderAndWriterAcrossAllLibrariesAndSamples() {
        val files = collectAllPersistentXmlFiles()
        assertTrue(files.size >= 150, "Expected at least 150 sample/library XML files, found ${files.size}")

        for (file in files) {
            val bytes = file.readBytes()
            val xml = bytes.toString(Charsets.UTF_8)

            // (a) Parser + TreeXmlReader reads the exact same Storable as ElectricXmlReader
            val fromElectric: Storable = StoreXmlReader(ElectricXmlReader(bytes.inputStream())).readStorable()
            val fromTreeReader: Storable = StoreXmlReader(TreeXmlReader(xml)).readStorable()

            val expectedXml = writeElectric(fromElectric)
            val reserializedFromTreeReader = writeElectric(fromTreeReader)
            assertEquals(expectedXml, reserializedFromTreeReader, "Reader mismatch for ${file.path}")

            // (b) TreeXmlWriter + XmlTreeSerializer produces identical output to ElectricXmlWriter
            val treeSerialized = writeTree(fromElectric)
            assertEquals(expectedXml, treeSerialized, "Serializer mismatch for ${file.path}")

            // (c) Direct in-memory tree clone matches Electric round-trip
            val treeWriter = TreeXmlWriter()
            StoreXmlWriter(treeWriter).writeStorable(fromElectric)
            val treeCloned: Storable = StoreXmlReader(TreeXmlReader(treeWriter.root)).readStorable()
            assertEquals(expectedXml, writeElectric(treeCloned), "Tree clone mismatch for ${file.path}")
        }
    }

    @Test
    fun shouldMatchElectricXmlForDocumentTextElements() {
        for (text in listOf("", "Simple markdown", "# Title\n\nCode: a < b && c > d 's' \"q\"")) {
            val doc = Document(DocumentType.Markdown, text)
            val electricXml = writeElectric(doc)
            val treeXml = writeTree(doc)
            assertEquals(electricXml, treeXml, "Document serializer mismatch for text='$text'")

            val readBackElectric = StoreXmlReader(ElectricXmlReader(electricXml.byteInputStream())).readStorable<Document>()
            val readBackTree = StoreXmlReader(TreeXmlReader(treeXml)).readStorable<Document>()
            assertEquals(readBackElectric.text, readBackTree.text, "Document reader mismatch for text='$text'")
        }
    }
}
