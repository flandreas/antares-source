package io.antarescircuit.antares.model.register

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic.NEGATIVE
import io.antarescircuit.antares.model.Logic.POSITIVE
import io.antarescircuit.jabbah.io.ElectricXmlReader
import io.antarescircuit.jabbah.io.ElectricXmlWriter
import io.antarescircuit.jabbah.io.StoreXmlReader
import io.antarescircuit.jabbah.io.StoreXmlWriter
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShiftRegisterStoreTest {
    @Test
    fun shouldRestoreConfigurationAndPortIdsRegardlessOfEditOrder() {
        AntaresTestRule.configure()
        val original = ShiftRegister().apply {
            parallelLoad = true
            combineDataBits = true
            parallelOutput = false
            numberOfStages = 13
            shiftDirection = true
            enableLogic = POSITIVE
            clockLogic = NEGATIVE
            shiftLoadLogic = NEGATIVE
            resetLogic = NEGATIVE
        }
        val output = ByteArrayOutputStream()
        StoreXmlWriter(ElectricXmlWriter(output)).writeStorable(original)
        val reader = StoreXmlReader(ElectricXmlReader(output.toByteArray().inputStream()))
        with(reader.readStorable<ShiftRegister>()) {
            assertEquals(13, numberOfStages)
            assertTrue(combineDataBits)
            assertEquals(13, getDataInput(0).bitWidth.width)
            assertTrue(shiftDirection && parallelLoad && !parallelOutput)
            assertEquals(POSITIVE, enableLogic)
            assertEquals(NEGATIVE, clockLogic)
            assertEquals(NEGATIVE, shiftLoadLogic)
            assertEquals(NEGATIVE, resetLogic)
            assertEquals(original.getPorts().associate { it.portId to it.name }, getPorts().associate { it.portId to it.name })
        }
    }
}
