// Dialogs of the truth table feature, mirroring the desktop's NewTruthTablePanel, ImportCSVPanel,
// CreateCircuitFromTruthTablePanel, AnalyseCircuitPanel and SaveTruthTablePanel.
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { Plus, Save, Sigma, Trash2 } from 'lucide-react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { askNewItemName, download, itemNames } from '../../projectActions'
import { RichName } from './RichName'
import { TruthTableGrid } from './TruthTableGrid'
import { truthTableApi, type ColumnSpec, type SynthesisType, type TableData, type TableSource } from './api'
import { t } from '../../../i18n/en/truthtableDialogs'

function uniqueName(base: string, existing: string[]): string {
	if (!existing.includes(base)) return base
	let i = 2
	while (existing.includes(`${base} ${i}`)) i++
	return `${base} ${i}`
}

const safeFileName = (name: string, fallback: string) => name.replace(/[^\w\- ]+/g, '').trim() || fallback

/** A form dialog with an error line and Cancel/confirm buttons; [submit] returns an error message or ''. */
function FormDialog({
	title,
	confirmLabel,
	onCancel,
	submit,
	children,
	wide,
	disabled,
}: {
	title: string
	confirmLabel: string
	onCancel: () => void
	submit: () => string | Promise<string>
	children: ReactNode
	wide?: boolean
	disabled?: boolean
}) {
	const [error, setError] = useState('')
	const [busy, setBusy] = useState(false)
	const onSubmit = async (e: FormEvent) => {
		e.preventDefault()
		// Submitting twice while the engine works would e.g. create two items
		if (busy) return
		setBusy(true)
		try {
			setError(await submit())
		} finally {
			setBusy(false)
		}
	}
	return (
		<DialogFrame title={title} onCancel={onCancel} wide={wide}>
			<form onSubmit={(e) => void onSubmit(e)}>
				<div className="dialog-body tt-form">
					{children}
					{error && (
						<div className="field-error" role="alert">
							{error}
						</div>
					)}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={onCancel}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" disabled={disabled}>
						{confirmLabel}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}

function Check({ label, checked, onChange, disabled }: { label: string; checked: boolean; onChange: (v: boolean) => void; disabled?: boolean }) {
	return (
		<label className={`tt-check${disabled ? ' disabled' : ''}`}>
			<input type="checkbox" checked={checked} disabled={disabled} onChange={(e) => onChange(e.target.checked)} />
			<span>{label}</span>
		</label>
	)
}

/** ---- New truth table / expressions */

export async function newTruthTable(): Promise<void> {
	await dialogs.custom<boolean>((done) => <NewTruthTableDialog done={done} />)
}

function NewTruthTableDialog({ done }: { done: (v: boolean | null) => void }) {
	const [name, setName] = useState(() => uniqueName(t('defaultTruthTableName'), itemNames('truthTable')))
	const [inputs, setInputs] = useState('A, B')
	const [outputs, setOutputs] = useState('Y')
	const nameInput = useRef<HTMLInputElement>(null)
	useEffect(() => nameInput.current?.select(), [])
	return (
		<FormDialog
			title={t('newTruthTableTitle')}
			confirmLabel={t('createTruthTable')}
			onCancel={() => done(null)}
			submit={async () => {
				if (itemNames('truthTable').includes(name.trim())) return t('nameExists')
				const error = await truthTableApi.createTruthTable(name.trim(), inputs, outputs)
				if (!error) done(true)
				return error
			}}
		>
			<label className="field">
				<span className="field-label">{t('name')}</span>
				<input ref={nameInput} className="input" value={name} autoFocus onChange={(e) => setName(e.target.value)} />
			</label>
			<label className="field">
				<span className="field-label">{t('inputsField')}</span>
				<input className="input mono" value={inputs} onChange={(e) => setInputs(e.target.value)} placeholder="A, B, C" />
			</label>
			<label className="field">
				<span className="field-label">{t('outputsField')}</span>
				<input className="input mono" value={outputs} onChange={(e) => setOutputs(e.target.value)} placeholder="Y, !Z" />
			</label>
		</FormDialog>
	)
}

export async function newExpression(): Promise<void> {
	const name = await askNewItemName(t('newExpressionsTitle'), 'expression', t('defaultExpressionsName'), t('createExpressions'))
	if (!name) return
	const error = await truthTableApi.createExpression(name)
	if (error) engine.message('error', t('newExpressionsTitle'), error)
}

/** ---- Columns of a truth table */

interface ColumnRow extends ColumnSpec {
	key: number
}

export async function editColumns(table: TableData): Promise<void> {
	await dialogs.custom<boolean>((done) => <ColumnsDialog table={table} done={done} />)
}

function ColumnsDialog({ table, done }: { table: TableData; done: (v: boolean | null) => void }) {
	const key = useRef(0)
	const rows = (names: string[]): ColumnRow[] => names.map((name, i) => ({ name, from: i, key: key.current++ }))
	const [inputs, setInputs] = useState(() => rows(table.inputs))
	const [outputs, setOutputs] = useState(() => rows(table.outputs.map((o) => o.name)))

	const list = (title: string, items: ColumnRow[], set: (v: ColumnRow[]) => void, base: string, max: number) => {
		const free = () => {
			const used = new Set([...inputs, ...outputs].map((c) => c.name))
			let i = items.length
			while (used.has(`${base}${i}`)) i++
			return `${base}${i}`
		}
		return (
			<section className="tt-columns">
				<header>
					<h3>{title}</h3>
					<button
						type="button"
						className="btn btn-sm"
						disabled={items.length >= max}
						onClick={() => set([...items, { name: free(), from: null, key: key.current++ }])}
					>
						<Plus size={14} /> {t('add')}
					</button>
				</header>
				{items.map((c, i) => (
					<div key={c.key} className="tt-column-row">
						<input
							className="input mono"
							value={c.name}
							aria-label={t('columnName', title, i + 1)}
							onChange={(e) => set(items.map((x) => (x.key === c.key ? { ...x, name: e.target.value } : x)))}
						/>
						<span className="tt-column-hint">{c.from === null ? t('newColumn') : ''}</span>
						<button
							type="button"
							className="icon-btn small"
							aria-label={t('removeColumn', c.name)}
							title={t('remove')}
							disabled={items.length <= 1}
							onClick={() => set(items.filter((x) => x.key !== c.key))}
						>
							<Trash2 size={14} />
						</button>
					</div>
				))}
			</section>
		)
	}

	const removedInputs = table.inputs.length - inputs.filter((c) => c.from !== null).length
	return (
		<FormDialog
			title={t('columnsTitle')}
			confirmLabel={t('apply')}
			onCancel={() => done(null)}
			submit={async () => {
				const strip = (c: ColumnRow): ColumnSpec => ({ name: c.name.trim(), from: c.from })
				const error = await truthTableApi.restructure(inputs.map(strip), outputs.map(strip))
				if (!error) done(true)
				return error
			}}
		>
			<div className="tt-columns-grid">
				{list(t('inputs'), inputs, setInputs, 'I', 8)}
				{list(t('outputs'), outputs, setOutputs, 'O', 8)}
			</div>
			<p className="tt-note">{t('columnsNote', removedInputs > 0)}</p>
		</FormDialog>
	)
}

/** ---- CSV import and export */

const CSV_KEY = 'antares.truthTableCsv'

export async function importCsv(): Promise<void> {
	await dialogs.custom<boolean>((done) => <CsvImportDialog done={done} />)
}

function CsvImportDialog({ done }: { done: (v: boolean | null) => void }) {
	const stored = (() => {
		try {
			return JSON.parse(localStorage.getItem(CSV_KEY) ?? '{}') as { headers?: boolean; inputColumns?: boolean }
		} catch {
			return {}
		}
	})()
	const [headers, setHeaders] = useState(stored.headers ?? true)
	const [inputColumns, setInputColumns] = useState(stored.inputColumns ?? false)
	const [file, setFile] = useState<File | null>(null)
	return (
		<FormDialog
			title={t('importCsvTitle')}
			confirmLabel={t('import')}
			disabled={!file}
			onCancel={() => done(null)}
			submit={async () => {
				if (!file) return ''
				try {
					localStorage.setItem(CSV_KEY, JSON.stringify({ headers, inputColumns }))
				} catch {
					// Storage unavailable
				}
				const error = await truthTableApi.importCsv(await file.text(), headers, inputColumns)
				if (!error) {
					done(true)
					engine.message('success', '', t('imported', file.name))
				}
				return error
			}}
		>
			<label className="field">
				<span className="field-label">{t('file')}</span>
				<input className="tt-file" type="file" accept=".csv,text/csv" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
			</label>
			<Check label={t('csvHeaders')} checked={headers} onChange={setHeaders} />
			<Check label={t('csvInputColumns')} checked={inputColumns} onChange={setInputColumns} />
			<p className="tt-note">{t('csvNote', inputColumns, headers)}</p>
		</FormDialog>
	)
}

export async function exportCsv(name: string) {
	const fileName = `${safeFileName(name, 'truth-table')}.csv`
	download(fileName, await truthTableApi.exportCsv(), 'text/csv')
	engine.message('success', '', t('exported', fileName))
}

/** ---- Synthesis */

export async function createCircuit(source: TableSource, suggestedName: string, sequential = false): Promise<void> {
	const types = await truthTableApi.synthesisTypes(source)
	await dialogs.custom<boolean>((done) => (
		<SynthesisDialog source={source} types={types} suggestedName={suggestedName} sequential={sequential} done={done} />
	))
}

function SynthesisDialog({
	source,
	types,
	suggestedName,
	sequential,
	done,
}: {
	source: TableSource
	types: SynthesisType[]
	suggestedName: string
	sequential: boolean
	done: (v: boolean | null) => void
}) {
	// Not the name of its source (e.g. the truth table), so the project tree doesn't show two items of one name
	const [name, setName] = useState(() => {
		const names = itemNames()
		return uniqueName(names.includes(suggestedName) ? t('circuitNameSuffix', suggestedName) : suggestedName, names)
	})
	const [type, setType] = useState(types[0]?.id ?? '')
	const [twoInput, setTwoInput] = useState(false)
	const [testcase, setTestcase] = useState(true)
	const supportsTwoInput = types.find((ty) => ty.id === type)?.twoInputGatesOnly ?? false
	return (
		<FormDialog
			title={t('synthesisTitle')}
			confirmLabel={t('createCircuit')}
			disabled={!name.trim()}
			onCancel={() => done(null)}
			submit={async () => {
				if (itemNames('circuit').includes(name.trim())) return t('circuitExists')
				const error = await truthTableApi.synthesize(source, name, type, supportsTwoInput && twoInput, !sequential && testcase)
				if (!error) done(true)
				return error
			}}
		>
			<label className="field">
				<span className="field-label">{t('circuitName')}</span>
				<input className="input" value={name} autoFocus onChange={(e) => setName(e.target.value)} />
			</label>
			<label className="field">
				<span className="field-label">{t('circuitType')}</span>
				<select className="input select" value={type} onChange={(e) => setType(e.target.value)}>
					{types.map((ty) => (
						<option key={ty.id} value={ty.id}>
							{ty.label}
						</option>
					))}
				</select>
			</label>
			<Check label={t('twoInputGates')} checked={supportsTwoInput && twoInput} disabled={!supportsTwoInput} onChange={setTwoInput} />
			{!sequential && <Check label={t('createTestcase')} checked={testcase} onChange={setTestcase} />}
		</FormDialog>
	)
}

/** ---- Saving a truth table or its expressions as new project items */

export async function saveAs(source: TableSource, kind: 'truthTable' | 'expression', base: string, open = false): Promise<boolean> {
	const title = kind === 'truthTable' ? t('saveTruthTableTitle') : t('saveExpressionsTitle')
	const name = await askNewItemName(title, kind, base, t('save'))
	if (!name) return false
	const error = await truthTableApi.saveAs(source, kind, name, open)
	if (error) {
		engine.message('error', title, error)
		return false
	}
	engine.message('success', '', t('saved', name))
	return true
}

/** ---- Circuit analysis */

export async function analyseCircuit() {
	await dialogs.unique<boolean>('analyse-circuit', async () => {
		const result = await truthTableApi.analyse()
		if (!result) return null
		if (result.error !== null) {
			const message = result.error
			return (done) => (
				<DialogFrame title={t('analyseTitle')} onCancel={() => done(null)}>
					<div className="dialog-body tt-prewrap">{message}</div>
					<div className="dialog-actions">
						<button type="button" className="btn btn-primary" autoFocus onClick={() => done(null)}>
							{t('ok')}
						</button>
					</div>
				</DialogFrame>
			)
		}
		return (done) => (
			<AnalysisDialog name={result.name} table={result.table} expressions={result.expressions} done={done} />
		)
	})
}

function AnalysisDialog({
	name,
	table,
	expressions,
	done,
}: {
	name: string
	table: TableData
	expressions: string[]
	done: (v: boolean | null) => void
}) {
	return (
		<DialogFrame title={t('analysisOf', name)} onCancel={() => done(null)} wide>
			<div className="dialog-body tt-analysis">
				<p className="tt-note">{t('analysisSummary', table.inputs.length, table.outputs.length, table.rows)}</p>
				<div className="tt-analysis-table">
					<TruthTableGrid table={table} />
				</div>
				<h3 className="tt-section-title">{t('minimizedExpressions')}</h3>
				<ExpressionList expressions={expressions} />
			</div>
			<div className="dialog-actions tt-analysis-actions">
				<button type="button" className="btn" onClick={() => void saveAs('analysis', 'truthTable', t('tableName', name), true).then((ok) => ok && done(true))}>
					<Save size={14} /> {t('saveTruthTable')}
				</button>
				<button type="button" className="btn" onClick={() => void saveAs('analysis', 'expression', t('expressionsName', name), true).then((ok) => ok && done(true))}>
					<Sigma size={14} /> {t('saveExpressions')}
				</button>
				<span className="status-spacer" />
				<button type="button" className="btn btn-primary" autoFocus onClick={() => done(null)}>
						{t('close')}
					</button>
			</div>
		</DialogFrame>
	)
}

/** Minimized expressions, one per line, selectable for copying. */
export function ExpressionList({ expressions }: { expressions: string[] }) {
	if (expressions.length === 0) return <div className="empty-small">{t('noOutputs')}</div>
	return (
		<pre className="tt-expressions">
			{expressions.map((e, i) => (
				<code key={i}>
					<RichName text={e} />
				</code>
			))}
		</pre>
	)
}
