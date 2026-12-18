// Typed access to the Kotlin `WebTruthTables` feature module.
import { useEffect, useRef, useState } from 'react'
import { engine } from '../../../core/engine'
import { useQuery } from '../../hooks'

/** A truth table, see `WebTruthTableJson.table`. Input values follow from the row index (input 0 is the MSB). */
export interface TableData {
	name: string
	description: string
	inputs: string[]
	outputs: Array<{
		name: string
		/** The name as written in the expression notation, e.g. "Y'" for "!Y" */
		label: string
		/** One character per row: 0, 1, X (don't care) or Z */
		values: string
	}>
	rows: number
	/** Values are only included for the first rows of very large tables */
	truncated: boolean
	stateColumnCount: number
	/** Karnaugh maps are available for tables with up to this many inputs */
	karnaughMaxInputs: number
}

export type CellValue = '0' | '1' | 'X'

export interface KarnaughRect {
	submap: number
	row: number
	column: number
	rowSpan: number
	columnSpan: number
}

export type KarnaughData =
	| { tooManyInputs: true; maxInputs: number }
	| {
			tooManyInputs: false
			rowVariables: string
			columnVariables: string
			submapVariables: string
			rowCodes: string[]
			columnCodes: string[]
			submapCodes: string[]
			/** cells[submap][row][column] is the truth table row of that cell */
			cells: number[][][]
			implicants: Array<{ text: string; rectangles: KarnaughRect[] }>
			expression: string
	  }

export interface ExpressionData {
	name: string
	text: string
	singleChar: boolean
}

export interface ExpressionCheck {
	error: { message: string; row: number; column: number } | null
	table: TableData | null
	expressions: string[]
}

export interface NotationSettings {
	notation: string
	omitAnd: boolean
	andParenthesis: boolean
	choices: Array<{ id: string; label: string }>
}

export interface SynthesisType {
	id: string
	label: string
	twoInputGatesOnly: boolean
}

export type AnalysisResult = { error: string } | { error: null; name: string; table: TableData; expressions: string[] }

/** Where synthesis and conversions take their truth table from. */
export type TableSource = 'truthTable' | 'expression' | 'analysis' | 'fsm'

/** Column of a restructured truth table: `from` is the index of the existing input/output, or null for a new one. */
export interface ColumnSpec {
	name: string
	from: number | null
}

const NOTATION_KEY = 'antares.expressionNotation'
let notationRestored = false

const parse = <T,>(json: string): T => JSON.parse(json) as T
const kotlin = () => engine.api.truthTables

/** Applies the notation settings stored in this browser, once; queries using the notation call it first. */
function restoreNotation() {
	if (notationRestored) return
	notationRestored = true
	try {
		const stored = localStorage.getItem(NOTATION_KEY)
		if (!stored) return
		const { notation, omitAnd, andParenthesis } = JSON.parse(stored) as NotationSettings
		void kotlin().setNotation(notation, omitAnd, andParenthesis)
	} catch {
		// Invalid or unavailable storage: keep the defaults
	}
}

/** Like `useQuery`, but keeps the previous result while the result for new arguments loads. */
function useStableQuery<T>(path: string, ...args: unknown[]): T | undefined {
	const value = useQuery<T>(path, ...args)
	const last = useRef(value)
	if (value !== undefined) last.current = value
	return last.current
}

/** ---- Queries of the open document, kept up to date */

export function useTable(): TableData | null | undefined {
	restoreNotation()
	return useQuery<TableData | null>('truthTables.table')
}

export function useExpressions(): string[] | undefined {
	restoreNotation()
	return useQuery<string[]>('truthTables.expressions')
}

export function useKarnaugh(column: number): KarnaughData | null | undefined {
	restoreNotation()
	return useStableQuery<KarnaughData | null>('truthTables.karnaugh', column)
}

export function useExpression(): ExpressionData | null | undefined {
	restoreNotation()
	return useQuery<ExpressionData | null>('truthTables.expression')
}

/** Pause in typing before expressions are checked. */
const CHECK_DELAY = 200

/**
 * Checks [text] while typing, after a short pause, and again when the notation changes. Keeps the previous result
 * until the new one arrived; only the latest check is applied.
 */
export function useExpressionCheck(text: string, singleChar: boolean): ExpressionCheck | null | undefined {
	restoreNotation()
	const notation = useNotation()
	const notationKey = notation && `${notation.notation}:${notation.omitAnd}:${notation.andParenthesis}`
	const [result, setResult] = useState<ExpressionCheck | null>()
	const checked = useRef(false)
	useEffect(() => {
		let current = true
		// The first check runs right away, so the editor appears without delay
		const timer = window.setTimeout(
			() =>
				void kotlin()
					.checkExpression(text, singleChar)
					.then((json) => {
						if (!current) return
						checked.current = true
						setResult(parse<ExpressionCheck | null>(json))
					}),
			checked.current ? CHECK_DELAY : 0,
		)
		return () => {
			current = false
			window.clearTimeout(timer)
		}
	}, [text, singleChar, notationKey])
	return result
}

export function useNotation(): NotationSettings | undefined {
	restoreNotation()
	return useQuery<NotationSettings>('truthTables.notation')
}

/** ---- Calls; the ones returning a string resolve to an error message or '' */

export const truthTableApi = {
	setNotation(notation: string, omitAnd: boolean, andParenthesis: boolean) {
		void kotlin().setNotation(notation, omitAnd, andParenthesis)
		try {
			localStorage.setItem(NOTATION_KEY, JSON.stringify({ notation, omitAnd, andParenthesis }))
		} catch {
			// Storage unavailable
		}
	},

	undo() {
		void kotlin().undo()
	},

	redo() {
		void kotlin().redo()
	},

	/** Creates and opens the truth table. */
	createTruthTable(name: string, inputs: string, outputs: string): Promise<string> {
		return kotlin().createTruthTable(name, inputs, outputs)
	},

	createExpression(name: string): Promise<string> {
		return kotlin().createExpression(name)
	},

	/** Sets output cells as one undo step; [column] counts inputs and outputs. */
	setCells(cells: Array<[row: number, column: number, value: CellValue]>) {
		if (cells.length === 0) return
		void kotlin().setCells(JSON.stringify(cells))
	},

	/** Cycles an output cell 0 → 1 → X → 0; [column] counts inputs and outputs. */
	cycleCell(row: number, column: number) {
		void kotlin().cycleCell(row, column)
	},

	paste(row: number, column: number, text: string): Promise<string> {
		return kotlin().paste(row, column, text)
	},

	restructure(inputs: ColumnSpec[], outputs: ColumnSpec[]): Promise<string> {
		return kotlin().restructure(JSON.stringify(inputs), JSON.stringify(outputs))
	},

	setName(name: string) {
		void kotlin().setName(name)
	},

	setDescription(description: string) {
		void kotlin().setDescription(description)
	},

	importCsv(text: string, headers: boolean, inputColumns: boolean): Promise<string> {
		return kotlin().importCsv(text, headers, inputColumns)
	},

	exportCsv(): Promise<string> {
		return kotlin().exportCsv()
	},

	setExpressionText(text: string) {
		void kotlin().setExpressionText(text)
	},

	setSingleChar(singleChar: boolean) {
		void kotlin().setSingleChar(singleChar)
	},

	async synthesisTypes(source: TableSource): Promise<SynthesisType[]> {
		return parse<SynthesisType[]>(await kotlin().synthesisTypes(source))
	},

	/** Creates and opens a circuit. */
	synthesize(source: TableSource, name: string, type: string, twoInputGatesOnly: boolean, createTestcase: boolean): Promise<string> {
		return kotlin().synthesize(source, name, type, twoInputGatesOnly, createTestcase)
	},

	/** Saves the truth table of [source] as truth table or as minimized expressions. */
	saveAs(source: TableSource, kind: 'truthTable' | 'expression', name: string, open: boolean): Promise<string> {
		return kotlin().saveAs(source, kind, name, open)
	},

	async analyse(): Promise<AnalysisResult | null> {
		restoreNotation()
		return parse<AnalysisResult | null>(await kotlin().analyse())
	},
}

/** The value of output [output] in [row] of [table]. */
export const outputValue = (table: TableData, output: number, row: number): string => table.outputs[output].values[row] ?? ''

/** The value of input [input] in [row]: input 0 is the most significant bit of the row index. */
export const inputValue = (table: TableData, input: number, row: number): string =>
	String((row >> (table.inputs.length - 1 - input)) & 1)
