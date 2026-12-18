import { translator, type Catalog } from '..'

export const en = {
	exportVhdl: 'Export VHDL…',
	exportVerilog: 'Export Verilog…',
} satisfies Catalog

export const t = translator('hdl', en)
