package io.antarescircuit.antares.model.hdl.vhdl

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.hdl.vhdl.VHDLGenerator
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.addressable.AsynchronousRAM
import io.antarescircuit.antares.model.addressable.SynchronousRAM
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.addressable.SynchronousRAMView
import kotlin.test.Test
import kotlin.test.assertContains

/** VHDL export of [SynchronousRAM] and [AsynchronousRAM]. */
class VHDLRAMTest : AbstractVHDLTest() {

    @Test
    fun shouldExportSynchronousRAMWithRegisteredRead() {
        val text = generate(buildSynchronousRAMCircuit(SynchronousRAM()))

        assertContains(text, "entity VHDL_SynchronousRAM is")
        assertContains(text, "        q <= memory(to_integer(unsigned(A)));")
        assertContains(text, "  D <= q when CS='1' and WR='0' else (others => 'Z');")
    }

    @Test
    fun shouldExportSynchronousRAMWithSeparateDataPorts() {
        val text = generate(buildSynchronousRAMCircuit(SynchronousRAM(separateDataPorts = true)))

        assertContains(text, "entity VHDL_SynchronousRAM_SeparateDataPorts is")
        assertContains(text, "    DI: in std_logic_vector((dataBitWidth - 1) downto 0);")
        assertContains(text, "  D <= q;")
    }

    @Test
    fun shouldExportAsynchronousRAMWithActiveLowControls() {
        val ram = AsynchronousRAM()
        val builder = TestCircuitBuilder("test")
        val ramView = builder.addVerticeView(AsynchronousRAMView(model = ram))
        builder.connect(builder.addInput("A", ram.addressWidth), ramView, ram.getAddressInput())
        builder.connect(builder.addInput("CE"), ramView, ram.getChipEnableInput())
        builder.connect(builder.addInput("OE"), ramView, ram.getOutputEnableInput())
        builder.connect(builder.addInput("WE"), ramView, ram.getWriteEnableInput())
        builder.connect(ramView, ram.getDataPort(), builder.addOutput("D", ram.dataWidth))

        val text = generate(builder.graph as DigitalGraph)

        assertContains(text, "entity VHDL_AsynchronousRAM is")
        assertContains(text, "    if CE='0' and WE='0' then")
        assertContains(text, "  D <= memory(to_integer(unsigned(A))) when CE='0' and OE='0' and WE='1' else (others => 'Z');")
    }

    private fun generate(graph: DigitalGraph): String {
        VHDLGenerator(testParams()).generateHDL(printer, graph)
        return printer.toString()
    }

    private fun buildSynchronousRAMCircuit(ram: SynchronousRAM): DigitalGraph {
        val builder = TestCircuitBuilder("test")
        val ramView = builder.addVerticeView(SynchronousRAMView(model = ram))
        builder.connect(builder.addInput("A", ram.addressWidth), ramView, ram.getAddressInput())
        builder.connect(builder.addInput("CLK"), ramView, ram.getClockInput())
        builder.connect(builder.addInput("CS"), ramView, ram.getChipSelectInput())
        builder.connect(builder.addInput("WR"), ramView, ram.getWriteInput())
        ram.getDataInput()?.let { builder.connect(builder.addInput("DI", ram.dataWidth), ramView, it) }
        builder.connect(ramView, ram.getDataPort(), builder.addOutput("D", ram.dataWidth))
        return builder.graph as DigitalGraph
    }
}
