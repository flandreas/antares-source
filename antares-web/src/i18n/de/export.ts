import type { Translation } from '..'
import type { en } from '../en/export'

export default {
	noWaveforms: 'Keine Signalverläufe aufgezeichnet',
	showOscilloscope: 'Zeige das Oszilloskop an (Ansicht → Oszilloskop anzeigen, während dem Bearbeiten). ',
	recordWaveforms:
		'Ziehe eine nummerierte Markierung links vom Oszilloskop, bis ihre Spitze an einer Leitung einrastet, simuliere dann und pausiere vor dem Exportieren. Stoppen der Simulation löscht die Aufzeichnung.',
	exported: (fileName) => `${fileName} exportiert`,
	exportCircuit: 'Schaltung exportieren',
	importCircuit: 'Schaltung importieren',
	importFailed: 'Schaltung konnte nicht importiert werden',
	notACircuit: (fileName) => `Die Datei «${fileName}» ist keine exportierte Antares-Schaltung.`,
	importCopiesTitle: 'Kopien importieren?',
	replaceTitle: 'Schaltungen ersetzen?',
	importCopies: 'Kopien importieren',
	replace: 'Ersetzen',
	imported: (name) => `«${name}» in das Verzeichnis «Import '${name}'» importiert`,
	exportWaveforms: 'Signalverläufe exportieren (VCD)',
	exportCircuitZip: 'Schaltung exportieren (.zip)',
	importCircuitZip: 'Schaltung importieren (.zip)…',
	createPoster: 'Poster erstellen…',
} satisfies Translation<typeof en>
