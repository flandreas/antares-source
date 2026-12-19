import { formatNumber, translator, type Catalog } from '..'

const count = (n: number, one: string, other: string) => (n === 1 ? `1 ${one}` : `${formatNumber(n)} ${other}`)

export const en = {
	cancel: 'Cancel',
	ok: 'OK',
	close: 'Close',
	name: 'Name',
	defaultTruthTableName: 'Truth table',
	newTruthTableTitle: 'New truth table',
	createTruthTable: 'Create truth table',
	nameExists: 'An item with this name already exists.',
	inputsField: 'Inputs (comma-separated, up to 8)',
	outputsField: 'Outputs (comma-separated, prefix ! for inverted)',
	newExpressionsTitle: 'New boolean expressions',
	defaultExpressionsName: 'Expressions',
	createExpressions: 'Create expressions',
	add: 'Add',
	columnName: (list: string, index: number) => `${list} ${index}`,
	newColumn: 'new',
	removeColumn: (name: string) => `Remove ${name}`,
	remove: 'Remove',
	columnsTitle: 'Inputs and outputs',
	apply: 'Apply',
	inputs: 'Inputs',
	outputs: 'Outputs',
	columnsNote: (removedInputs: boolean) =>
		`Values of existing outputs are kept.${removedInputs ? ' Removed inputs keep the rows where they were 0.' : ''} The change can be undone.`,
	importCsvTitle: 'Import CSV',
	import: 'Import',
	imported: (file: string) => `Imported ${file}`,
	file: 'File',
	csvHeaders: 'First line contains column names',
	csvInputColumns: 'Lines contain the input values',
	csvNote: (inputColumns: boolean, headers: boolean) =>
		`Values are 0, 1 or X. ${inputColumns ? 'Rows are matched by their input values.' : 'Lines fill the rows in order.'} ${
			headers ? 'Columns are matched by name.' : inputColumns ? 'Inputs come first, then outputs.' : 'Each line holds the outputs only.'
		}`,
	exported: (file: string) => `Exported ${file}`,
	circuitNameSuffix: (name: string) => `${name} circuit`,
	synthesisTitle: (source: 'truthTable' | 'expression' | 'analysis' | 'fsm'): string =>
		source === 'expression' ? 'Circuit from expressions' : source === 'fsm' ? 'Circuit from state machine' : 'Circuit from truth table',
	createCircuit: 'Create circuit',
	circuitExists: 'A circuit with this name already exists.',
	circuitName: 'Circuit name',
	circuitType: 'Circuit type',
	twoInputGates: 'Two-input gates only',
	createTestcase: 'Create test case from truth table',
	saveTruthTableTitle: 'Save truth table',
	saveExpressionsTitle: 'Save expressions',
	save: 'Save',
	saved: (name: string) => `Saved “${name}”`,
	analyseTitle: 'Analyze circuit',
	analysisOf: (name: string) => `Analysis of ${name}`,
	analysisSummary: (inputs: number, outputs: number, rows: number) =>
		`${count(inputs, 'input', 'inputs')}, ${count(outputs, 'output', 'outputs')}, ${formatNumber(rows)} rows, computed by simulating every input combination.`,
	minimizedExpressions: 'Minimized expressions',
	saveTruthTable: 'Save truth table…',
	saveExpressions: 'Save expressions…',
	tableName: (name: string) => `${name} table`,
	expressionsName: (name: string) => `${name} expressions`,
	noOutputs: 'No outputs.',
} satisfies Catalog

export const t = translator('truthtableDialogs', en)
