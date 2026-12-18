import { translator, type Catalog } from '..'

export const en = {
	newTruthTable: 'Truth table…',
	newExpressions: 'Boolean expressions…',
	analyseCircuit: 'Analyze circuit…',
} satisfies Catalog

export const t = translator('truthtable', en)
