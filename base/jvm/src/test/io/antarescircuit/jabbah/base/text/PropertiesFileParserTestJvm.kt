package io.antarescircuit.jabbah.base.text

import java.io.File
import java.io.StringReader
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PropertiesFileParserTestJvm {

	@Test
	fun shouldParseTranslationsFromResources() {
		PropertiesFileParserTestJvm::class.java.getResourceAsStream("/jabbah-base_en.properties").use {
			val properties = String(it.readAllBytes(), Charsets.UTF_8)
			val map = PropertiesFileParser.parse(properties)
			assertTrue(map.isNotEmpty())
		}
	}

	/** All translation files of the repository parse exactly as `java.util.Properties` reads them. */
	@Test
	fun shouldParseLikeJavaProperties() {
		val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
		val files = root.walkTopDown()
			.onEnter { it.name != "build" && it.name != "node_modules" && !it.name.startsWith(".") }
			.filter { it.isFile && it.name.endsWith(".properties") && it.parentFile.name == "rsc" }
			.toList()
		assertTrue(files.isNotEmpty())
		for (file in files) {
			val text = file.readText()
			val expected = Properties().apply { load(StringReader(text)) }.entries.associate { (k, v) -> k as String to v as String }
			assertEquals(expected, PropertiesFileParser.parse(text), file.path)
		}
	}
}
