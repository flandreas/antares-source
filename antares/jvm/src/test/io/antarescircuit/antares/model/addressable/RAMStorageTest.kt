package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.addressable.SynchronousRAMView
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Storing and loading [SynchronousRAM] and [AsynchronousRAM] keeps their options and port ids. */
class RAMStorageTest {

    @BeforeTest
    fun setup() {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldStoreSynchronousRAMOptions() {
        val view = SynchronousRAMView(model = SynchronousRAM(separateDataPorts = true).apply {
            addressWidth = BitWidth.BW_4
            dataWidth = BitWidth.BW_16
            nonVolatile = true
            loadDataSource = true
            dataSource = "data.txt"
        })

        val ram = StorableCloner.clone(view).model

        assertTrue(ram.separateDataPorts)
        assertEquals(BitWidth.BW_4, ram.addressWidth)
        assertEquals(BitWidth.BW_16, ram.dataWidth)
        assertEquals(BitWidth.BW_16, ram.getDataInput()!!.bitWidth)
        assertTrue(ram.nonVolatile)
        assertTrue(ram.loadDataSource)
        assertEquals("data.txt", ram.dataSource)
        assertEquals(view.model.getDataInput()!!.portId, ram.getDataInput()!!.portId)
        assertEquals(view.model.getClockInput().portId, ram.getClockInput().portId)
    }

    @Test
    fun shouldStoreSynchronousRAMWithSharedDataPort() {
        val ram = StorableCloner.clone(SynchronousRAMView()).model

        assertTrue(!ram.separateDataPorts)
        assertNull(ram.getDataInput())
    }

    @Test
    fun shouldStoreAsynchronousRAM() {
        val view = AsynchronousRAMView(model = AsynchronousRAM().apply {
            addressWidth = BitWidth.BW_16
            dataWidth = BitWidth.BW_4
        })

        val ram = StorableCloner.clone(view).model

        assertEquals(BitWidth.BW_16, ram.addressWidth)
        assertEquals(BitWidth.BW_4, ram.dataWidth)
        assertEquals(Logic.NEGATIVE, ram.getWriteEnableInput().logic)
        assertEquals(view.model.getWriteEnableInput().portId, ram.getWriteEnableInput().portId)
    }
}
