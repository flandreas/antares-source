package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.Language
import io.antarescircuit.jabbah.edit.model.text.Translation
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** How the web editor's text fields change texts that may have translations ([withText]). */
class WithTextTest {

	private val language = System.getProperty("user.language")

	@AfterTest
	fun restoreLanguage() {
		System.setProperty("user.language", language)
	}

	@Test
	fun editInAnotherLanguageReplacesSingleLanguageText() {
		System.setProperty("user.language", "de")
		val renamed = TranslatableText(Language.English, "Circuit").withText("Zähler")
		// Still shown after switching back to English
		assertEquals("Zähler", renamed.getTranslation(Language.English))
		assertEquals("Zähler", renamed.getTranslation(Language.German))
	}

	@Test
	fun editOfTranslatedTextKeepsOtherLanguages() {
		System.setProperty("user.language", "de")
		val text = TranslatableText(listOf(Translation(Language.English, "Adder"), Translation(Language.German, "Addierer")))
		val edited = text.withText("Volladdierer")
		assertEquals("Adder", edited.getTranslation(Language.English))
		assertEquals("Volladdierer", edited.getTranslation(Language.German))
	}
}
