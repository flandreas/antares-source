package io.antarescircuit.antares.web

import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayNameTest {

	@Test
	fun keepsSubscriptsAndShowsOverlines() {
		assertEquals("Parent_v2", displayName("Parent_v2"))
		assertEquals("SR Flip-Flop P̅R̅E̅/C̅L̅R̅ (Neg)", displayName("SR Flip-Flop !(PRE)\\/!(CLR) (Neg)"))
		assertEquals("A_(out)", displayName("A_(out)"))
	}

	@Test
	fun editedOverlinesBecomeMarkupAgain() {
		assertEquals("!(CLR)2", nameFromDisplay("C̅L̅R̅" + "2"))
		assertEquals("!(A B)", nameFromDisplay(displayName("!(A B)")))
		assertEquals("Parent_v2", nameFromDisplay(displayName("Parent_v2")))
		val flipFlop = "SR Flip-Flop !(PRE)\\/!(CLR) (Neg)"
		assertEquals("SR Flip-Flop !(PRE)\\/!(CLR) \\(Neg\\)", nameFromDisplay(displayName(flipFlop)))
		assertEquals(displayName(flipFlop), displayName(nameFromDisplay(displayName(flipFlop))))
	}
}
