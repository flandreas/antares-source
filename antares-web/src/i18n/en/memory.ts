import { formatNumber, translator, type Catalog } from '..'

const bits = (n: number) => (n === 1 ? '1 bit' : `${n} bits`)
const cells = (n: number) => (n === 1 ? '1 cell' : `${formatNumber(n)} cells`)

export const en = {
	/** e.g. "256 cells × 8 bit (256 bytes)"; [size] is already formatted */
	capacity: (cells: number, dataWidth: number, size: string, unit: 'bytes' | 'KiB' | 'MiB' | 'GiB' | 'TiB') =>
		`${formatNumber(cells)} cells × ${dataWidth} bit (${size} ${unit})`,
	bits,
	defaultName: 'Memory',
	numberedName: (n: number) => `Memory ${n}`,
	enterName: 'Please enter a name.',
	nameExists: 'An item with this name already exists.',
	newMemory: 'New memory',
	name: 'Name',
	addressWidth: 'Address width',
	dataWidth: 'Data width',
	largeMemory: 'Large memory',
	largeMemoryWarning: (capacity: string) => `This size uses ${capacity} and may slow down the browser or exceed storage limits.`,
	createLargeAnyway: 'Create this large memory anyway',
	cancel: 'Cancel',
	createMemory: 'Create memory',
	shrinkAddressTitle: 'Shrink address width?',
	/** [from] and [to]: widths as formatted by `bits`, shown in bold */
	shrinkAddressMessage: (from: string, oldCells: number, to: string, newCells: number) =>
		`Reducing the address width from ${from} (${cells(oldCells)}) to ${to} (${cells(newCells)}) will discard all cells at addresses above ${formatNumber(newCells - 1)}.`,
	shrink: 'Shrink',
	largeTitle: 'Create a large memory?',
	growAddressMessage: (to: string, capacity: string) =>
		`Increasing the address width to ${to} allocates ${capacity}, which may slow down the browser or exceed storage limits.`,
	increaseSize: 'Increase size',
	shrinkDataTitle: 'Shrink data width?',
	shrinkDataMessage: (from: string, to: string, cut: number) =>
		`Reducing the data width from ${from} to ${to} will cut off the upper ${bits(cut)} of every cell value.`,
	growDataMessage: (to: string, capacity: string) =>
		`Increasing the data width to ${to} allocates ${capacity}, which may slow down the browser or exceed storage limits.`,
	memory: 'Memory',
	size: 'Size',
	/** [contents]: the name of the ROM property, shown in italics */
	romHint: (contents: string) =>
		`To use this memory in a circuit, select a ROM and choose it as ${contents}. The ROM loads these contents whenever the simulation starts.`,
	referencedContents: 'Referenced memory contents',
	typeMemory: 'Memory',
	typeRom: 'ROM',
	typeRam: 'RAM',
	typeLookupTable: 'Lookup table',
	editContents: 'Edit contents…',
	ramStored: 'Non-volatile: these contents were kept from the last simulation, which starts with them. Start the simulation to edit them.',
	ramNotSimulating: 'RAM contents exist only while simulating. Start the simulation to view and edit them; turn on Non-volatile to keep them between runs.',
	loadedFrom: (name: string) => `Loaded from memory ${name} whenever the simulation starts.`,
	openMemory: 'Open memory',
	resize: 'Resize',
	close: 'Close',
	closeTitle: 'Close (Esc)',
	newMemoryAction: 'Memory…',
} satisfies Catalog

export const t = translator('memory', en)
