package io.antarescircuit.antares.model.flipflop

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.jabbah.io.ElectricXmlReader
import io.antarescircuit.jabbah.io.ElectricXmlWriter
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.io.StoreXmlWriter
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class FlipFlopStoreTest {

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldRestoreJKInputLogic() {
        for (jLogic in Logic.entries) {
            for (kLogic in Logic.entries) {
                val original = JKFlipFlop().apply {
                    this.jLogic = jLogic
                    this.kLogic = kLogic
                }
                val restored = read<JKFlipFlop>(write(original))
                assertEquals(jLogic, restored.jLogic)
                assertEquals(kLogic, restored.kLogic)
                assertEquals(jLogic, restored.jInput.logic)
                assertEquals(kLogic, restored.kInput.logic)
                assertEquals(original.jInput.name, restored.jInput.name)
                assertEquals(original.kInput.name, restored.kInput.name)
            }
        }
    }

    @Test
    fun shouldRestoreTInputLogic() {
        for (logic in Logic.entries) {
            val original = TFlipFlop().apply {
                tLogic = logic
            }
            val restored = read<TFlipFlop>(write(original))
            assertEquals(logic, restored.tLogic)
            assertEquals(logic, restored.tInput.logic)
            assertEquals(original.tInput.name, restored.tInput.name)
        }
    }

    @Test
    fun shouldRestoreSRInputLogic() {
        for (setLogic in Logic.entries) {
            for (resetLogic in Logic.entries) {
                val original = SRFlipFlop().apply {
                    this.setLogic = setLogic
                    this.resetLogic = resetLogic
                }
                val restored = read<SRFlipFlop>(write(original))
                assertEquals(setLogic, restored.setLogic)
                assertEquals(resetLogic, restored.resetLogic)
                assertEquals(setLogic, restored.setInput.logic)
                assertEquals(resetLogic, restored.resetInput.logic)
                assertEquals(original.setInput.name, restored.setInput.name)
                assertEquals(original.resetInput.name, restored.resetInput.name)
            }
        }
    }

    @Test
    fun shouldDefaultToPositiveInputLogicWhenAttributesAreMissing() {
        val jkXml = write(JKFlipFlop())
        assertFalse(jkXml.contains(" jLogic="))
        assertFalse(jkXml.contains(" kLogic="))
        val jk = read<JKFlipFlop>(jkXml)
        assertEquals(Logic.POSITIVE, jk.jLogic)
        assertEquals(Logic.POSITIVE, jk.kLogic)
        assertEquals(Logic.POSITIVE, jk.jInput.logic)
        assertEquals(Logic.POSITIVE, jk.kInput.logic)
        assertEquals("J", jk.jInput.name)
        assertEquals("K", jk.kInput.name)

        val tXml = write(TFlipFlop())
        assertFalse(tXml.contains(" tLogic="))
        val t = read<TFlipFlop>(tXml)
        assertEquals(Logic.POSITIVE, t.tLogic)
        assertEquals(Logic.POSITIVE, t.tInput.logic)
        assertEquals("T", t.tInput.name)
    }

    private fun write(flipFlop: AbstractFlipFlop): String {
        val output = ByteArrayOutputStream()
        StoreXmlWriter(ElectricXmlWriter(output)).writeStorable(flipFlop)
        return output.toString(Charsets.UTF_8)
    }

    private fun <T : AbstractFlipFlop> read(xml: String): T =
        StoreXmlReader(ElectricXmlReader(xml.byteInputStream())).readStorable()
}
