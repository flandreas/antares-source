import { useCallback, useState } from 'react'
import { ArrowDown, ArrowUp, Copy, ListChecks, MoreHorizontal, Pencil, Play, Plus, Trash2 } from 'lucide-react'
import { EmptyState } from '../../EmptyState'
import { dialogs } from '../../Dialogs'
import { MenuButton, type MenuEntry } from '../../Menu'
import type { DocumentEditorProps } from '../registry'
import { statusOf, testcasesApi, useTestcases, useTestResults, type TestcaseInfo, type TestResult } from './api'
import { CodeText, ScriptEditor } from './ScriptEditor'
import { failureText, reportResults, showResults, staleText, StatusIcon, summarize } from './TestResults'
import { t as m } from '../../../i18n/en/tests'
import { FieldRow, NumberField, Switch, TextArea } from './fields'

const scriptHelp = () => (
	<>
		<p>
			<CodeText text={m('scriptHelp1')} />
		</p>
		<p>
			<CodeText text={m('scriptHelp2')} />
		</p>
	</>
)

const EXAMPLE_SCRIPT = 'A  B  Y\n0  0  0\n1  1  1'

/** Test cases of the open digital circuit (desktop: "Test cases" pane and test results pane). */
export function TestsPanel({ state }: DocumentEditorProps) {
	const list = useTestcases()
	const snapshot = useTestResults()
	const [selectedId, setSelectedId] = useState<number | null>(null)
	const [running, setRunning] = useState(false)
	// The test vectors being typed: they count before they are stored (on blur), so Run is enabled while typing
	const [draft, setDraft] = useState<{ id: number; script: string } | null>(null)
	const isBlank = (t: TestcaseInfo) => !(draft?.id === t.id ? draft.script : t.script).trim()

	const circuitUuid = state.circuit?.uuid ?? null
	// Results of this circuit, from a circuit or project run
	const results = (snapshot?.results ?? []).filter((r) => r.circuitUuid === circuitUuid)
	const resultOf = (t: TestcaseInfo) => results.find((r) => r.testcaseId === t.id)
	// Edits after the run make its results outdated; they stay visible, dimmed
	const stale = !!snapshot && snapshot.revision !== state.revision

	const items = list?.items ?? []
	const selected = items.find((t) => t.id === selectedId) ?? items[0] ?? null
	const editable = !!list?.editable
	const canRun = !!list?.digital && !list.simulating

	/** Runs tests, showing the busy state meanwhile. */
	const runTests = useCallback(async (run: () => Promise<TestResult[]>, scope: string | null) => {
		setRunning(true)
		try {
			reportResults(await run(), scope)
		} finally {
			setRunning(false)
		}
	}, [])

	if (list === undefined) return null
	if (!list) return <div className="inspector-empty">{m('openCircuitForTests')}</div>
	if (!list.digital) {
		return (
			<div className="panel-scroll inspector-body">
				<EmptyState icon={<ListChecks size={18} />} title={m('noAnalogTests')}>
					{m('digitalOnly')}
				</EmptyState>
			</div>
		)
	}

	const add = async () => {
		const name = await dialogs.prompt({
			title: m('newTestCase'),
			label: m('name'),
			initial: uniqueName(m('defaultTestName'), items),
			confirmLabel: m('create'),
			validate: (v) => (v.trim() ? null : m('pleaseEnterName')),
		})
		if (!name) return
		const id = await testcasesApi.raw.add(name.trim())
		if (id >= 0) setSelectedId(id)
	}

	const rename = async (t: TestcaseInfo) => {
		const name = await dialogs.prompt({ title: m('renameTestCase'), label: m('name'), initial: t.name, confirmLabel: m('rename') })
		if (name?.trim()) void testcasesApi.raw.setProperty(t.id, 'name', name.trim())
	}

	const duplicate = async (t: TestcaseInfo) => {
		const name = await dialogs.prompt({
			title: m('duplicateTestCase'),
			label: m('nameOfCopy'),
			initial: uniqueName(m('copyName', t.name), items),
			confirmLabel: m('duplicate'),
		})
		if (!name?.trim()) return
		const id = await testcasesApi.raw.duplicate(t.id, name.trim())
		if (id >= 0) setSelectedId(id)
	}

	const remove = async (t: TestcaseInfo) => {
		const ok = await dialogs.confirm({
			title: m('deleteTestCase'),
			message: m('deleteTestCaseQuestion', t.name),
			confirmLabel: m('delete'),
			danger: true,
		})
		if (ok) void testcasesApi.raw.delete(t.id)
	}

	const runOne = (t: TestcaseInfo) => void runTests(() => testcasesApi.run([t.id]), circuitUuid)

	const itemMenu = (t: TestcaseInfo, index: number): MenuEntry[] => [
		{ label: m('run'), icon: <Play size={14} />, disabled: !canRun || isBlank(t), onSelect: () => runOne(t) },
		'separator',
		{ label: m('renameEntry'), icon: <Pencil size={14} />, disabled: !editable, onSelect: () => void rename(t) },
		{ label: m('duplicateEntry'), icon: <Copy size={14} />, disabled: !editable, onSelect: () => void duplicate(t) },
		{ label: m('moveUp'), icon: <ArrowUp size={14} />, disabled: !editable || index === 0, onSelect: () => testcasesApi.raw.move(t.id, -1) },
		{
			label: m('moveDown'),
			icon: <ArrowDown size={14} />,
			disabled: !editable || index === items.length - 1,
			onSelect: () => testcasesApi.raw.move(t.id, 1),
		},
		'separator',
		{ label: m('deleteEntry'), icon: <Trash2 size={14} />, danger: true, disabled: !editable, onSelect: () => void remove(t) },
	]

	const moreMenu = (): MenuEntry[] => [
		{
			label: m('runProject'),
			icon: <ListChecks size={14} />,
			disabled: !canRun,
			onSelect: () => void runTests(() => testcasesApi.runProject(), null),
		},
		{
			label: m('showLastResults'),
			disabled: !snapshot || snapshot.results.length === 0,
			onSelect: () => snapshot && void showResults(snapshot.results, undefined, stale),
		},
	]

	const summary = results.length > 0 ? summarize(results) : null

	return (
		<div className="panel-scroll inspector-body tests-panel">
			<div className="feature-toolbar">
				<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void add()}>
					<Plus size={14} /> {m('newTest')}
				</button>
				<button
					type="button"
					className="btn btn-sm"
					disabled={!canRun || items.length === 0 || items.every(isBlank) || running}
					onClick={() => void runTests(() => testcasesApi.runAll(), circuitUuid)}
					title={items.length > 0 && items.every(isBlank) ? m('addVectorsFirst') : m('runAllTitle')}
				>
					{running ? <span className="spinner small" /> : <Play size={13} />} {m('runAll')}
				</button>
				<span className="feature-toolbar-spacer" />
				<MenuButton entries={moreMenu} className="icon-btn small" title={m('more')} align="right">
					<MoreHorizontal size={15} />
				</MenuButton>
			</div>

			{list.simulating && <div className="hint">{m('stopToEditTests')}</div>}

			{summary && (
				<button
					type="button"
					className={`tests-summary ${summary.status}${stale ? ' stale' : ''}`}
					onClick={() => void showResults(results, undefined, stale)}
					title={stale ? staleText() : m('showResults')}
				>
					<StatusIcon status={summary.status} />
					<span className="tests-summary-text">
						<span className="truncate">{summary.text}</span>
						{stale && <span className="truncate tests-summary-stale">{m('editedSinceRun')}</span>}
					</span>
					<span className="tests-summary-link">{m('details')}</span>
				</button>
			)}

			{items.length === 0 ? (
				<EmptyState icon={<ListChecks size={18} />} title={m('noTestsYet')}>
					{m('noTestsText')}
				</EmptyState>
			) : (
				<div className={`feature-list${stale ? ' tests-stale' : ''}`} role="listbox" aria-label={m('testCases')}>
					{items.map((t, i) => {
						const result = resultOf(t)
						return (
							<div
								key={t.id}
								role="option"
								aria-selected={t.id === selected?.id}
								className={`feature-item${t.id === selected?.id ? ' selected' : ''}${t.ignored ? ' muted' : ''}`}
								onClick={() => setSelectedId(t.id)}
								onDoubleClick={() => editable && void rename(t)}
							>
								<StatusIcon status={result ? statusOf(result) : null} />
								<span className="truncate feature-item-name">{t.name || m('unnamed')}</span>
								{t.ignored && <span className="badge">{m('ignored')}</span>}
								<button
									type="button"
									className="icon-btn small row-action"
									title={isBlank(t) ? m('blankReason') : m('run')}
									aria-label={m('run')}
									disabled={!canRun || running || isBlank(t)}
									onClick={(e) => {
										e.stopPropagation()
										runOne(t)
									}}
								>
									<Play size={13} />
								</button>
								<span onClick={(e) => e.stopPropagation()}>
									<MenuButton entries={() => itemMenu(t, i)} className="icon-btn small row-action" title={m('more')} align="right">
										<MoreHorizontal size={15} />
									</MenuButton>
								</span>
							</div>
						)
					})}
				</div>
			)}

			{selected && (
				<TestcaseDetails
					key={`${circuitUuid}:${selected.id}`}
					testcase={selected}
					result={resultOf(selected)}
					stale={stale}
					editable={editable}
					onDraft={(script) => setDraft({ id: selected.id, script })}
				/>
			)}
		</div>
	)
}

function TestcaseDetails({
	testcase: t,
	result,
	stale,
	editable,
	onDraft,
}: {
	testcase: TestcaseInfo
	result?: TestResult
	stale: boolean
	editable: boolean
	onDraft: (script: string) => void
}) {
	const set = (key: string, value: string | boolean | number) => testcasesApi.raw.setProperty(t.id, key, String(value))
	const check = useCallback((script: string) => testcasesApi.check(t.id, script), [t.id])
	return (
		<section className="prop-group feature-details">
			<h3 className="truncate">{t.name || m('unnamed')}</h3>
			<ScriptEditor
				label={m('testVectors')}
				title={m('testVectorsOf', t.name)}
				value={t.script}
				readOnly={!editable}
				check={check}
				onCommit={(s) => set('script', s)}
				onDraft={onDraft}
				placeholder={EXAMPLE_SCRIPT}
				example
				help={scriptHelp()}
				rows={9}
			/>
			{result && statusOf(result) === 'failed' && (
				<button
					type="button"
					className={`test-inline-result${stale ? ' stale' : ''}`}
					onClick={() => void showResults([result], result, stale)}
					title={stale ? staleText() : m('showDetails')}
				>
					<StatusIcon status="failed" size={13} />
					<span className="truncate">{result.error ?? m('failedWith', failureText(result))}</span>
					{stale && <span className="test-inline-stale">{m('beforeEdits')}</span>}
				</button>
			)}
			<FieldRow label={m('ignore')} inline>
				<Switch checked={t.ignored} disabled={!editable} onChange={(v) => set('ignored', v)} />
			</FieldRow>
			<FieldRow label={m('skipDelayCheck')} inline title={m('skipDelayCheckTitle')}>
				<Switch checked={t.skipPropDelayCheck} disabled={!editable} onChange={(v) => set('skipPropDelayCheck', v)} />
			</FieldRow>
			<FieldRow label={m('maxIterations')} title={m('maxIterationsTitle')}>
				<NumberField value={t.iterations} min={1} disabled={!editable} onCommit={(n) => set('iterations', n)} />
			</FieldRow>
			<FieldRow label={m('description')} stacked>
				<TextArea value={t.description} disabled={!editable} onCommit={(v) => set('description', v)} />
			</FieldRow>
		</section>
	)
}

/** Returns [base], or [base] with the lowest free number appended. */
export function uniqueName(base: string, items: Array<{ name: string }>): string {
	const names = new Set(items.map((i) => i.name))
	if (!names.has(base)) return base
	for (let n = 2; ; n++) if (!names.has(`${base} ${n}`)) return `${base} ${n}`
}
