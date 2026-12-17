package io.antarescircuit.antares.model.register

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.jabbah.io.ElectricXmlReader
import io.antarescircuit.jabbah.io.ElectricXmlWriter
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.io.StoreXmlWriter
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RegisterStoreTest {

    @Test
    fun shouldRestoreRegisterConfiguration() {
        AntaresTestRule.configure()
        val original = Register().apply {
            bitWidth = BitWidth.BW_12
            masterSlave = true
            useOutputEnable = true
            clockLogic = NEGATIVE
            writeEnableLogic = POSITIVE
            outputEnableLogic = POSITIVE
            clearLogic = NEGATIVE
        }
        val output = ByteArrayOutputStream()
        StoreXmlWriter(ElectricXmlWriter(output)).writeStorable(original)
        val reader = StoreXmlReader(ElectricXmlReader(output.toByteArray().inputStream()))
        with(reader.readStorable<Register>()) {
            assertEquals(BitWidth.BW_12, bitWidth)
            assertEquals(bitWidth, dataInput.bitWidth)
            assertEquals(bitWidth, dataOutput.bitWidth)
            assertTrue(masterSlave)
            assertTrue(useOutputEnable)
            assertTrue(dataOutput.canBeUndefined)
            assertEquals(NEGATIVE, clock.logic)
            assertEquals(POSITIVE, writeEnable.logic)
            assertEquals(POSITIVE, outputEnable.logic)
            assertEquals(NEGATIVE, clear.logic)
        }
    }
}
