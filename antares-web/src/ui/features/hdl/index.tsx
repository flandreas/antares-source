// HDL export: "Export VHDL…" and "Export Verilog…" in the Export menu.
import { FileCode2 } from 'lucide-react'
import { exportMenuActions, register } from '../registry'

const showHdlExport = async (language: 'vhdl' | 'verilog') => (await import('./ExportHdlDialog')).showHdlExport(language)
import './hdl.css'

register(
	exportMenuActions,
	(a) => a.label,
	{
		label: 'Export VHDL…',
		icon: <FileCode2 size={15} />,
		scope: 'circuit',
		enabled: (state) => state.circuit?.type === 'Digital' && !state.document,
		run: () => showHdlExport('vhdl'),
	},
	{
		label: 'Export Verilog…',
		icon: <FileCode2 size={15} />,
		scope: 'circuit',
		enabled: (state) => state.circuit?.type === 'Digital' && !state.document,
		run: () => showHdlExport('verilog'),
	},
)
