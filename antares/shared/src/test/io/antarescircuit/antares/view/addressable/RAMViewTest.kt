package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.properties.FilePath
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.assertNotEquals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RAMViewTest {

	private val ramView: RAMView

	init {
		AntaresTestRule.configure()
		ramView = RAMView()
	}

	@Test
	fun shouldUpdateLabelWhenSettingAddressWidth() {
		ramView.addressWidth = BitWidth.BW_16

		assertEquals("RAM 64Ki x 8", ramView.label.text)
	}

	@Test
	fun shouldUpdateLabelWhenSettingText() {
		ramView.text = TranslatableText("Test")

		assertEquals("Test", ramView.label.text)
	}

	@Test
	fun shouldResetLabelWhenClearingText() {
		ramView.text = TranslatableText("Test")
		ramView.text = null

		assertEquals("RAM 256 x 8", ramView.label.text)
	}

	@Test
	fun shouldPersistText() {
		ramView.text = TranslatableText("Test")

		val clone = StorableCloner.clone(ramView)

		assertEquals("Test", clone.label.text)
	}

	@Test
	fun shouldLabelTheNewRamsAsRam() {
		for (view in listOf(SynchronousRAMView(), AsynchronousRAMView())) {
			assertEquals("RAM 256 x 8", view.label.text)
			assertNotEquals("RAM", view.type)
		}
	}

	@Test
	fun shouldDrawTheNewRamsAsWideAsTheDeprecatedOne() {
		for (view in listOf(SynchronousRAMView(), AsynchronousRAMView())) {
			assertEquals(ramView.width, view.width)
		}
	}

    @Test
    fun shouldPersistAndClearDataFilePathsForEveryRamView() {
        for (view in listOf(ramView, SynchronousRAMView(), AsynchronousRAMView())) {
            view.model.dataSource = "original.txt"
            assertEquals(FilePath("original.txt"), view.dataSource)

            view.dataSource = FilePath("directory/memory dump.txt")
            assertEquals("directory/memory dump.txt", view.model.dataSource)
            val clone = StorableCloner.clone(view)
            assertEquals(view.dataSource, clone.dataSource)

            view.dataSource = null
            assertNull(view.model.dataSource)
            assertNull(view.dataSource)
        }
    }
}
