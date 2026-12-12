package io.antarescircuit.antares.model.hdl.verilog

import io.antarescircuit.antares.TestCircuitBuilder
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.addressable.AsynchronousRAM
import io.antarescircuit.antares.model.addressable.SynchronousRAM
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.addressable.SynchronousRAMView
import kotlin.test.Test
import kotlin.test.assertContains

/** Verilog export of [SynchronousRAM] and [AsynchronousRAM]. */
class VerilogRAMTest : AbstractVerilogTest() {

    @Test
    fun shouldExportSynchronousRAMWithRegisteredRead() {
        val result = generate(buildSynchronousRAMCircuit(SynchronousRAM().apply {
            addressWidth = BitWidth.BW_4
            dataWidth = BitWidth.BW_16
        }))

        assertContains(result, "module Verilog_SynchronousRAM #(")
        assertContains(result, "  inout [dataBitWidth-1:0] D);")
        assertContains(result, "      if (WR) begin\n        memory[A] <= D;\n        q <= D;\n      end else begin\n        q <= memory[A];")
        assertContains(result, "assign D = (CS && !WR) ? q : {dataBitWidth{1'bz}};")
        assertContains(result, "    .addrBitWidth(4),\n    .dataBitWidth(16)\n")
    }

    @Test
    fun shouldExportSynchronousRAMWithSeparateDataPorts() {
        val result = generate(buildSynchronousRAMCircuit(SynchronousRAM(separateDataPorts = true)))

        assertContains(result, "module Verilog_SynchronousRAM_SeparateDataPorts #(")
        assertContains(result, "  input [dataBitWidth-1:0] DI,\n  output [dataBitWidth-1:0] D);")
        assertContains(result, "memory[A] <= DI;")
        assertContains(result, "assign D = q;")
        assertContains(result, "    .DI(DI),\n")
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

        val result = generate(builder.graph as DigitalGraph)

        assertContains(result, "module Verilog_AsynchronousRAM #(")
        assertContains(result, "    if (!CE && !WE)\n      memory[A] = D;")
        assertContains(result, "assign D = (!CE && !OE && WE) ? memory[A] : {dataBitWidth{1'bz}};")
        assertContains(result, "    .WE(WE),\n")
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
