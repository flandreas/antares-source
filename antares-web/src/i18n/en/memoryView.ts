import { formatNumber, translator, type Catalog } from '..'

type Format = 'hex' | 'dec' | 'oct' | 'bin'

const labels = { hex: 'Hex', dec: 'Dec', oct: 'Oct', bin: 'Bin' }
const names = { hex: 'hexadecimal', dec: 'decimal', oct: 'octal', bin: 'binary' }
const cells = (n: number) => (n === 1 ? '1 cell' : `${formatNumber(n)} cells`)

export const en = {
	/** The short name of a number format, e.g. "Hex" */
	formatLabel: (format: Format) => labels[format],
	invalidValue: 'Invalid value',
	tooManyToCopy: (max: number) => `At most ${max} cells can be copied at once.`,
	invalidAddress: (max: string, format: Format) => `Enter an address between 0 and ${max} (${labels[format].toLowerCase()}, or 0x… for hex).`,
	fillFailed: 'Fill failed',
	clearMemory: 'Clear memory',
	clearRamQuestion: 'Set all cells of this RAM to zero?',
	clear: 'Clear',
	ramCleared: 'Cleared RAM contents',
	memoryCleared: (undoShortcut: string) => `Memory cleared · ${undoShortcut} undoes it`,
	importFailed: 'Import failed',
	imported: (file: string) => `Imported ${file}`,
	exported: (file: string) => `Exported ${file}`,
	exportAmd: 'Antares memory dump (.amd)',
	exportRaw: 'Logisim raw image (.raw)',
	exportHex: 'Logisim addressed words (.hex)',
	goToCurrent: 'Go to current address',
	fillEntry: 'Fill…',
	importEntry: 'Import…',
	address: 'Address',
	value: 'Value',
	disassembly: 'Disassembly',
	comment: 'Comment',
	selectedRange: (from: string, to: string, count: number) => `${from}–${to} · ${cells(count)}`,
	addressAt: (address: string) => `Address ${address}`,
	readOnlyWhileSimulating: 'Read-only while simulating',
	editableWhileSimulating: 'Editable while simulating',
	readOnly: 'Read-only',
	cellsPerRow: 'Cells per row',
	oneCellPerRow: 'One cell per row, with comments',
	nCellsPerRow: (n: number) => `${n} cells per row`,
	list: 'List',
	numberFormat: 'Number format',
	addressPlaceholder: (format: Format) => `Address (${labels[format].toLowerCase()})`,
	goToAddress: (format: Format) => `Go to address (${names[format]})`,
	/** Tooltip of the address field: in which format addresses are typed, and the shortcut */
	goToTitle: (addressFormat: Format, format: Format, shortcut: string) =>
		`${addressFormat === format ? `Address in ${names[format]}` : `Addresses are ${names[addressFormat]} in ${labels[format]} mode`}${addressFormat === 'hex' ? '' : ', or 0x… for hex'} (${shortcut})`,
	currentTitle: 'Select the cell the simulation accesses',
	current: 'Current',
	fillTitle: 'Fill a range of cells with a value',
	clearTitle: 'Set all cells to zero and remove comments',
	importTitle: 'Load an Antares or Logisim memory image',
	overflowTitle: 'Fill, clear, and import',
	moreActions: 'More memory actions',
	exportTitle: 'Export memory dump',
	exportMemory: 'Export memory',
	export: 'Export',
	memoryCells: 'Memory cells',
	previousPage: 'Previous page',
	nextPage: 'Next page',
	size: (cells: number, dataWidth: number) => `${formatNumber(cells)} × ${dataWidth} bit`,
	enterValidAddresses: 'Enter valid addresses.',
	firstAfterLast: 'The first address must not be after the last.',
	fillCells: 'Fill cells',
	fromAddress: 'From address',
	toAddress: 'To address',
	valueIn: (format: Format) => `Value (${labels[format].toLowerCase()})`,
	cancel: 'Cancel',
	fill: 'Fill',
} satisfies Catalog

export const t = translator('memoryView', en)
