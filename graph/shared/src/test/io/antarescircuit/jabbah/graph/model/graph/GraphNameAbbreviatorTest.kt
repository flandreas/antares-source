package io.antarescircuit.jabbah.graph.model.graph

import kotlin.test.Test
import kotlin.test.assertEquals

class GraphNameAbbreviatorTest {

	@Test
	fun shouldNotAbbreviateShortNames() {
		assertEquals("", GraphNameAbbreviator.abbreviate(""))
		assertEquals("A", GraphNameAbbreviator.abbreviate("A"))
		assertEquals("Bla", GraphNameAbbreviator.abbreviate("Bla"))
		assertEquals("Half Adder", GraphNameAbbreviator.abbreviate("Half Adder"))
		assertEquals("Halbaddierer", GraphNameAbbreviator.abbreviate("Halbaddierer"))
		assertEquals("Volladdierer", GraphNameAbbreviator.abbreviate("Volladdierer"))
	}

	@Test
	fun shouldTrim() {
		assertEquals("Bla", GraphNameAbbreviator.abbreviate(" Bla "))
	}

	@Test
	fun shouldUseFirstLetterOfWordsAsUppercase() {
		assertEquals("MFC", GraphNameAbbreviator.abbreviate("My first circuit"))
		assertEquals("ACNW", GraphNameAbbreviator.abbreviate("A circuit name with many words"))
	}

	@Test
	fun shouldSplitHyphenatedWordsAndKeepNumbers() {
		assertEquals("4BA", GraphNameAbbreviator.abbreviate("4-Bit-Addierer"))
		assertEquals("16BR", GraphNameAbbreviator.abbreviate("16-Bit-Register"))
	}

	@Test
	fun shouldKeepEmojiAndOtherScripts() {
		assertEquals("⚡️ Sub 子回路 🔌", GraphNameAbbreviator.abbreviate("⚡️ Sub 子回路 🔌"))
		assertEquals("⚡S子🔌", GraphNameAbbreviator.abbreviate("⚡️ Subcircuit 子回路 🔌"))
	}

	@Test
	fun shouldKeepLongSingleWordsReadable() {
		assertEquals("Ampelsteuerung", GraphNameAbbreviator.abbreviate("Ampelsteuerung"))
		assertEquals("Siebensegmentdekoder", GraphNameAbbreviator.abbreviate(" Siebensegmentdekoder "))
		@Suppress("SpellCheckingInspection")
		assertEquals("Siebensegmentanz…", GraphNameAbbreviator.abbreviate("Siebensegmentanzeigetreiber"))
	}

	@Test
	fun shouldKeepShortRichTextAndAbbreviateLongRichText() {
		assertEquals("!(Rich Text)_(12)", GraphNameAbbreviator.abbreviate("!(Rich Text)_(12)"))
		assertEquals("RTNL", GraphNameAbbreviator.abbreviate("!(Rich Text)_(Name long)"))
	}
}
