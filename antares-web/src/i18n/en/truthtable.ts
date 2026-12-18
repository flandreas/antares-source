import { translator, type Catalog } from '..'

export const en = {
	newTruthTable: 'Truth table…',
	newExpressions: 'Boolean expressions…',
	analyseCircuit: 'Analyze circuit…',
	shortcutSetCells: 'Set the selected outputs to 0, 1 or don’t care',
	shortcutCycleCell: 'Cycle the selected output',
	shortcutExtendSelection: 'Extend the selection',
	shortcutClearSelection: 'Clear the selection',
} satisfies Catalog

export const t = translator('truthtable', en)
