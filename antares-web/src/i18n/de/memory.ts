import { formatNumber, type Translation } from '..'
import type { en } from '../en/memory'

const bits = (n: number) => `${n} Bit`
const cells = (n: number) => (n === 1 ? '1 Zelle' : `${formatNumber(n)} Zellen`)
const units = { bytes: 'Bytes', KiB: 'KiB', MiB: 'MiB', GiB: 'GiB', TiB: 'TiB' }

export default {
	capacity: (count, dataWidth, size, unit) => `${formatNumber(count)} Zellen × ${dataWidth} Bit (${size} ${units[unit]})`,
	bits,
	defaultName: 'Speicher',
	numberedName: (n) => `Speicher ${n}`,
	enterName: 'Bitte gib einen Namen ein.',
	nameExists: 'Ein Element mit diesem Namen existiert bereits.',
	newMemory: 'Neuer Speicherinhalt',
	name: 'Name',
	addressWidth: 'Adressbreite',
	dataWidth: 'Datenbreite',
	largeMemory: 'Grosser Speicher',
	largeMemoryWarning: (capacity) =>
		`Diese Grösse belegt ${capacity} und kann den Browser verlangsamen oder die Speichergrenzen überschreiten.`,
	createLargeAnyway: 'Diesen grossen Speicher trotzdem erzeugen',
	cancel: 'Abbrechen',
	createMemory: 'Speicher erzeugen',
	shrinkAddressTitle: 'Adressbreite verkleinern?',
	shrinkAddressMessage: (from, oldCells, to, newCells) =>
		`Wenn Du die Adressbreite von ${from} (${cells(oldCells)}) auf ${to} (${cells(newCells)}) verkleinerst, gehen alle Zellen mit Adressen über ${formatNumber(newCells - 1)} verloren.`,
	shrink: 'Verkleinern',
	largeTitle: 'Grossen Speicher erzeugen?',
	growAddressMessage: (to, capacity) =>
		`Eine Adressbreite von ${to} belegt ${capacity} und kann den Browser verlangsamen oder die Speichergrenzen überschreiten.`,
	increaseSize: 'Vergrössern',
	shrinkDataTitle: 'Datenbreite verkleinern?',
	shrinkDataMessage: (from, to, cut) =>
		`Wenn Du die Datenbreite von ${from} auf ${to} verkleinerst, werden die oberen ${bits(cut)} jedes Zellenwerts abgeschnitten.`,
	growDataMessage: (to, capacity) =>
		`Eine Datenbreite von ${to} belegt ${capacity} und kann den Browser verlangsamen oder die Speichergrenzen überschreiten.`,
	memory: 'Speicher',
	size: 'Grösse',
	romHint: (contents) =>
		`Um diesen Speicher in einer Schaltung zu verwenden, wähle ein ROM aus und wähle ihn dort als ${contents}. Das ROM lädt diesen Inhalt bei jedem Start der Simulation.`,
	referencedContents: 'Referenzierter Speicherinhalt',
	typeMemory: 'Speicher',
	typeRom: 'ROM',
	typeRam: 'RAM',
	typeLookupTable: 'Lookup-Tabelle',
	editContents: 'Inhalt bearbeiten…',
	ramStored: 'Nichtflüchtig: Dieser Inhalt ist von der letzten Simulation erhalten geblieben, die nächste startet damit. Starte die Simulation, um ihn zu bearbeiten.',
	ramNotSimulating: 'RAM-Inhalte existieren nur während der Simulation. Starte die Simulation, um sie anzusehen und zu bearbeiten; mit «Nichtflüchtig» bleiben sie zwischen den Simulationen erhalten.',
	loadedFrom: (name) => `Wird bei jedem Start der Simulation aus dem Speicher ${name} geladen.`,
	openMemory: 'Speicher öffnen',
	resize: 'Grösse ändern',
	close: 'Schliessen',
	closeTitle: 'Schliessen (Esc)',
	newMemoryAction: 'Speicherinhalt…',
} satisfies Translation<typeof en>
