// HDL export: "Export VHDL…" and "Export Verilog…" in the Export menu.
import { FileCode2 } from 'lucide-react'
import { exportMenuActions, register } from '../registry'

const showHdlExport = async (language: 'vhdl' | 'verilog') => (await import('./ExportHdlDialog')).showHdlExport(language)
import './hdl.css'
import { t } from '../../../i18n/en/hdl'

register(
	exportMenuActions,
	(a) => a.id,
	{
		id: 'vhdl',
		get label() {
			return t('exportVhdl')
		},
		icon: <FileCode2 size={15} />,
		scope: 'circuit',
		enabled: (state) => state.circuit?.type === 'Digital' && !state.document,
		run: () => showHdlExport('vhdl'),
	},
	{
		id: 'verilog',
		get label() {
			return t('exportVerilog')
		},
		icon: <FileCode2 size={15} />,
		scope: 'circuit',
		enabled: (state) => state.circuit?.type === 'Digital' && !state.document,
		run: () => showHdlExport('verilog'),
	},
)
