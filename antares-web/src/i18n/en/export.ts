import { translator, type Catalog } from '..'

export const en = {
	noWaveforms: 'No waveforms recorded',
	showOscilloscope: 'Show the oscilloscope (View → Show oscilloscope, while editing). ',
	recordWaveforms:
		'Drag a numbered marker from the left of the oscilloscope until its tip snaps onto a wire, then simulate and pause before exporting. Stopping the simulation clears the recording.',
	exported: (fileName: string) => `Exported ${fileName}`,
	exportCircuit: 'Export circuit',
	importCircuit: 'Import circuit',
	importFailed: 'Couldn’t import the circuit',
	notACircuit: (fileName: string) => `The file “${fileName}” is not an exported Antares circuit.`,
	importCopiesTitle: 'Import copies?',
	replaceTitle: 'Replace circuits?',
	importCopies: 'Import copies',
	replace: 'Replace',
	imported: (name: string) => `Imported “${name}” into the folder “Import '${name}'”`,
	exportWaveforms: 'Export waveforms (VCD)',
	exportCircuitZip: 'Export circuit (.zip)',
	importCircuitZip: 'Import circuit (.zip)…',
	createPoster: 'Create poster…',
} satisfies Catalog

export const t = translator('export', en)
