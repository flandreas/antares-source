// Exports of the open circuit: images (SVG/PNG/JPEG), oscilloscope waveforms (VCD) and single circuits as
// bundles compatible with Antares Desktop (desktop: Export menu, ExportMetaGraphAction, ImportMetaGraphAction).
import { Activity, FileDown, FileUp } from 'lucide-react'
import { engine } from '../../../core/engine'
import { dialogs } from '../../Dialogs'
import { download } from '../../projectActions'
import { exportMenuActions, projectMenuActions, register } from '../registry'
import { simulationApi } from '../simulation/api'
import { exportApi } from './api'
import { fileNameOf as safeFileName } from '../../projectActions'
import './export.css'

/** Desktop bundles are ZIP files with one XML file (`ExportMetaGraphAction.EXPORT_FILE_EXTENSION`). */
const BUNDLE_EXTENSION = 'zip'

/** Downloads the oscilloscope's recorded digital waveforms (desktop: `ExportVcdAction`). */
async function exportVcd() {
	const result = await exportApi.vcd()
	if (!result) return
	if ('error' in result) {
		// The only error: no probe recorded digital signals
		const shown = simulationApi.current()?.options.oscilloscope.checked
		engine.message(
			'info',
			'No waveforms recorded',
			`${shown ? '' : 'Show the oscilloscope (View → Show oscilloscope, while editing). '}Drag a numbered marker from the left of the oscilloscope until its tip snaps onto a wire, then simulate and pause before exporting. Stopping the simulation clears the recording.`,
		)
		return
	}
	const fileName = `${safeFileName(engine.state.circuit?.name ?? '', 'waveforms')}.vcd`
	download(fileName, result.vcd, 'text/plain')
	engine.message('success', '', `Exported ${fileName}`)
}

/** Downloads the open circuit with its sub-circuits as bundle that Antares Desktop can import. */
async function exportCircuit() {
	const circuit = engine.state.circuit
	if (!circuit) return
	const result = await exportApi.circuitBundle(circuit.uuid)
	if (!result) return
	if ('error' in result) {
		engine.message('error', 'Export circuit', result.error)
		return
	}
	const fileName = `${safeFileName(result.name, 'circuit')}.${BUNDLE_EXTENSION}`
	const { strToU8, zipSync } = await import('fflate')
	download(fileName, zipSync({ [`${safeFileName(result.name, 'circuit')}.cir`]: strToU8(result.xml) }, { level: 6 }), 'application/zip')
	engine.message('success', '', `Exported ${fileName}`)
}

/** Lets the user pick a circuit bundle and imports it into a new folder of the open project. */
function importCircuit(): Promise<void> {
	return new Promise((resolve) => {
		const input = document.createElement('input')
		input.type = 'file'
		input.accept = `.${BUNDLE_EXTENSION}`
		input.onchange = async () => {
			const file = input.files?.[0]
			if (file) await importCircuitFile(file)
			resolve()
		}
		input.click()
	})
}

async function importCircuitFile(file: File) {
	const name = file.name.replace(/\.[^.]*$/, '')
	let xml: string
	try {
		const { strFromU8, unzipSync } = await import('fflate')
		const entries = Object.values(unzipSync(new Uint8Array(await file.arrayBuffer())))
		if (entries.length !== 1) throw new Error('Expected one file')
		xml = strFromU8(entries[0])
	} catch {
		engine.message('error', 'Import circuit', `The file “${file.name}” is not an exported Antares circuit.`)
		return
	}
	// Like the desktop: each confirmed conflict sets its flag and the import runs again
	let replace = false
	let copySystem = false
	let result = await exportApi.importCircuitBundle(xml, name, replace, copySystem)
	while (result?.result === 'conflict' || result?.result === 'systemConflict') {
		const system = result.result === 'systemConflict'
		if (system ? copySystem : replace) break // already confirmed; avoid asking forever
		const ok = await dialogs.confirm({
			title: system ? 'Import copies?' : 'Replace circuits?',
			message: <div className="export-message">{result.message}</div>,
			confirmLabel: system ? 'Import copies' : 'Replace',
			danger: !system,
		})
		if (!ok) return
		if (system) copySystem = true
		else replace = true
		result = await exportApi.importCircuitBundle(xml, name, replace, copySystem)
	}
	if (!result) return
	if (result.result === 'success') engine.message('success', '', `Imported “${name}” into the folder “Import '${name}'”`)
	else engine.message('error', 'Import circuit', result.message)
}

register(
	exportMenuActions,
	(a) => a.label,
	{
		label: 'Export waveforms (VCD)',
		icon: <Activity size={15} />,
		scope: 'circuit',
		enabled: (state) => state.circuit?.type === 'Digital' && !state.document,
		run: exportVcd,
	},
	{
		label: 'Export circuit (.zip)',
		icon: <FileDown size={15} />,
		scope: 'circuit',
		enabled: (state) => !!state.circuit && !state.document,
		run: exportCircuit,
	},
)

register(projectMenuActions, (a) => a.label, {
	label: 'Import circuit (.zip)…',
	icon: <FileUp size={15} />,
	enabled: (state) => !!state.project && state.mode !== 'simulate',
	run: importCircuit,
})
