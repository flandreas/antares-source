import { formatNumber, translator, type Catalog } from '..'

const count = (n: number, one: string, other: string) => (n === 1 ? `1 ${one}` : `${formatNumber(n)} ${other}`)

export const en = {
	// Notation menu
	notation: 'Notation',
	notationTitle: 'Notation of minimized expressions',
	omitAnd: 'Omit AND for single-character names',
	andParenthesis: 'Put AND terms in parentheses',
	// Truth table editor
	karnaughUnavailable: (max: number, inputs: number) =>
		`Karnaugh maps are available for up to ${max} inputs; this table has ${inputs}.`,
	view: 'View',
	table: 'Table',
	karnaughMap: 'Karnaugh map',
	stateColumns: 'The columns of state tables can’t be changed',
	columnsTitle: 'Add, remove or rename inputs and outputs',
	columns: 'Columns…',
	importCsv: 'Import CSV…',
	exportCsv: 'Export CSV',
	createCircuit: 'Create circuit…',
	tableTip: (copy: string, paste: string) =>
		`Click an output to cycle 0, 1 and X (don’t care), or move with the arrow keys and type 0, 1 or X. Drag to select a block; ${copy}/${paste} copy and paste.`,
	gridCellLabel: (output: string, row: number, inputs: string, value: string) => `${output}, row ${row} (${inputs}): ${value}`,
	tableTipTouch: 'Tap an output to cycle 0, 1 and X (don’t care).',
	readOnly: 'Read-only.',
	minimizedExpressions: 'Minimized expressions',
	saveAsExpressions: 'Save as expressions…',
	expressionsName: (name: string) => `${name} expressions`,
	tableName: (name: string) => `${name} table`,
	// Expression editor
	errorAt: (row: number, column: number, message: string) => `Line ${row}, column ${column}: ${message}`,
	inputsOutputs: (inputs: number, outputs: number) => `${count(inputs, 'input', 'inputs')}, ${count(outputs, 'output', 'outputs')}`,
	enterAssignment: 'Enter one assignment per line, e.g. Y = A * B',
	singleChar: 'One-character variables',
	saveAsTruthTable: 'Save as truth table…',
	booleanExpressions: 'Boolean expressions',
	expressionPlaceholder: "One assignment per line, e.g. Y = A * B' + C",
	noValidExpressions: 'No valid expressions.',
	noneYet: 'None yet.',
	examples: 'Examples',
	exampleArithmetic: 'Arithmetic',
	exampleLogic: 'Logic',
	exampleProgramming: 'Programming',
	exampleVerbose: 'Verbose',
	exampleXor: 'XOR operator',
	truthTable: 'Truth table',
	tableAppears: 'The truth table appears once the expressions are valid.',
	// Inspectors
	properties: 'Properties',
	name: 'Name',
	description: 'Description',
	structure: 'Structure',
	inputs: 'Inputs',
	outputs: 'Outputs',
	rows: 'Rows',
	stateBits: 'State bits',
	tips: 'Tips',
	tipDontCare: 'X marks a don’t-care output; minimization may choose 0 or 1.',
	tipInverted: 'Prefix an output name with ! to synthesize its inverted function.',
	tipUndo: 'All edits can be undone with ⌘Z.',
	syntax: 'Syntax',
	syntaxAssignment: "One assignment per line, e.g. Y = A * B' + C.",
	syntaxOperators: "AND: * · ∧ & && AND, OR: + ∨ | || OR, XOR: ^ ⊕ XOR, NOT: ' ¬ ~ ! NOT, and NAND, NOR, XNOR. Words may be lower case.",
	syntaxPrecedence: 'NOT binds strongest, then AND, XOR and OR: A + B ^ C * D is A + (B ^ (C * D)).',
	syntaxOmitAnd: "With one-character variables, AND can be omitted: Y = AB' + C.",
	syntaxConstants: 'Constants: 0 and 1, or true and false.',
	// Karnaugh map and grid
	karnaughTooManyInputs: (max: number) => `Karnaugh maps are available for truth tables with up to ${max} inputs.`,
	output: 'Output',
	karnaughTip: 'Click or press Enter/Space on a cell to cycle 0, 1 and X; use arrow keys to move.',
	hoverRow: (row: number, assignment: string) => ` · Row ${row}: ${assignment}`,
	cellLabel: (row: number, assignment: string, value: string) => `Row ${row}: ${assignment}, value ${value}`,
	paste: 'Paste',
	truncated: (shown: number, rows: number) => `Showing the first ${formatNumber(shown)} of ${formatNumber(rows)} rows.`,
} satisfies Catalog

export const t = translator('truthtableEditor', en)
