package io.antarescircuit.antares.model.flipflop.d

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.jabbah.io.ElectricXmlReader
import io.antarescircuit.jabbah.io.ElectricXmlWriter
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.io.StoreXmlWriter
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DFlipFlopStoreTest {

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldRestoreTriggerAndDataLogic() {
        for (trigger in Trigger.entries) {
            for (logic in Logic.entries) {
                val original = DFlipFlop().apply {
                    this.trigger = trigger
                    dataLogic = logic
                }
                val restored = read(write(original))
                assertEquals(trigger, restored.trigger)
                assertEquals(logic, restored.dataLogic)
                assertEquals(logic, restored.dataInput.logic)
                assertEquals(original.dataInput.name, restored.dataInput.name)
            }
        }
    }

    @Test
    fun shouldDefaultToEdgeTriggerWhenStoredTriggerIsMissing() {
        val xml = write(DFlipFlop()).replace(Regex(" trigger='[^']*'"), "")
        assertFalse(xml.contains(" trigger="))
        assertEquals(Trigger.EDGE, read(xml).trigger)
    }

    private fun write(flipFlop: DFlipFlop): String {
        val output = ByteArrayOutputStream()
        StoreXmlWriter(ElectricXmlWriter(output)).writeStorable(flipFlop)
        return output.toString(Charsets.UTF_8)
    }

    private fun read(xml: String): DFlipFlop =
        StoreXmlReader(ElectricXmlReader(xml.byteInputStream())).readStorable()
}
