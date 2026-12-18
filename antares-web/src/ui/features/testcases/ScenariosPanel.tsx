import { useCallback, useState } from 'react'
import { EmptyState } from '../../EmptyState'
import {
	ArrowDown,
	ArrowUp,
	Circle,
	Copy,
	FlaskConical,
	Footprints,
	MoreHorizontal,
	Pencil,
	Play,
	Plus,
	Square,
	Trash2,
	Clapperboard,
	Milestone,
} from 'lucide-react'
import { DialogFrame, dialogs } from '../../Dialogs'
import { MenuButton, type MenuEntry } from '../../Menu'
import { useStoredState } from '../../hooks'
import { scenarioModeLabel } from '../simulation'
import type { DocumentEditorProps } from '../registry'
import { scenariosApi, useScenarioState, type ScenarioInfo, type ScenarioState, type ScenarioStepInfo, type UsecaseInfo } from './api'
import { CodeText, ScriptEditor } from './ScriptEditor'
import { FieldRow, NumberField, Switch, TextArea, TextField } from './fields'
import { uniqueName } from './TestsPanel'
import { t } from '../../../i18n/en/tests'

const api = () => scenariosApi.raw

/** Scenarios, scenario steps and use cases of the open circuit (desktop: "Scenarios" and "Use cases" panes). */
export function ScenariosPanel({ state: editorState }: DocumentEditorProps) {
	const rawState = useScenarioState()
	const [view, setView] = useStoredState<'scenarios' | 'usecases'>('antares.scenariosView', 'scenarios')
	if (rawState === undefined) return null
	if (!rawState) return <div className="inspector-empty">{t('openCircuitForScenarios')}</div>
	const simulating = rawState.simulating || editorState.mode === 'simulate'
	const state: ScenarioState = { ...rawState, simulating, editable: rawState.editable && !simulating }
	return (
		<div className="panel-scroll inspector-body scenarios-panel">
			<div className="feature-switch">
				<div className="segmented small" role="tablist">
					<button type="button" role="tab" aria-selected={view === 'scenarios'} className={view === 'scenarios' ? 'selected' : ''} onClick={() => setView('scenarios')}>
						{t('scenarios')}
						{state.scenarios.length > 0 && <span className="count">{state.scenarios.length}</span>}
					</button>
					<button type="button" role="tab" aria-selected={view === 'usecases'} className={view === 'usecases' ? 'selected' : ''} onClick={() => setView('usecases')}>
						{t('useCases')}
						{state.usecases.length > 0 && <span className="count">{state.usecases.length}</span>}
					</button>
				</div>
			</div>
			{view === 'scenarios' ? <Scenarios state={state} /> : <Usecases state={state} />}
		</div>
	)
}

/** ---- Scenarios */

function Scenarios({ state }: { state: ScenarioState }) {
	const { editable, simulating } = state
	const selectedScenario = state.scenarios.find((s) => s.id === state.selectedScenario) ?? null
	const selectedStep = selectedScenario?.steps.find((s) => s.id === state.selectedStep) ?? null

	const addScenario = async () => {
		const name = await askName(t('newScenario'), uniqueName(t('defaultScenarioName'), state.scenarios), t('create'))
		if (name) api().addScenario(name)
	}

	const addStep = async (s: ScenarioInfo) => {
		const name = await askName(t('newStepOf', s.name), uniqueName(t('defaultStepName'), s.steps), t('addStep'))
		if (name) api().addStep(s.id, name)
	}

	const rename = async (s: ScenarioInfo, step?: ScenarioStepInfo) => {
		const name = await askName(step ? t('renameStep') : t('renameScenario'), (step ?? s).name, t('rename'))
		if (name) api().setProperty(s.id, step?.id ?? -1, 'name', name)
	}

	const remove = async (s: ScenarioInfo, step?: ScenarioStepInfo) => {
		const ok = await dialogs.confirm({
			title: step ? t('deleteStep') : t('deleteScenario'),
			message: step ? t('deleteStepQuestion', step.name, s.name) : t('deleteScenarioQuestion', s.name, s.steps.length),
			confirmLabel: t('delete'),
			danger: true,
		})
		if (ok) api().delete(s.id, step?.id ?? -1)
	}

	const select = (s: ScenarioInfo, step?: ScenarioStepInfo) => {
		const isSelected = s.id === state.selectedScenario && (step?.id ?? null) === state.selectedStep
		if (isSelected) api().select(-1, -1)
		else api().select(s.id, step?.id ?? -1)
	}

	const scenarioMenu = (s: ScenarioInfo, index: number): MenuEntry[] => [
		{ label: t('addStepEntry'), icon: <Plus size={14} />, disabled: !editable, onSelect: () => void addStep(s) },
		{ label: t('renameEntry'), icon: <Pencil size={14} />, disabled: !editable, onSelect: () => void rename(s) },
		{ label: t('moveUp'), icon: <ArrowUp size={14} />, disabled: !editable || index === 0, onSelect: () => api().move(s.id, -1, -1) },
		{ label: t('moveDown'), icon: <ArrowDown size={14} />, disabled: !editable || index === state.scenarios.length - 1, onSelect: () => api().move(s.id, -1, 1) },
		'separator',
		{ label: t('deleteEntry'), icon: <Trash2 size={14} />, danger: true, disabled: !editable, onSelect: () => void remove(s) },
	]

	const stepMenu = (s: ScenarioInfo, step: ScenarioStepInfo, index: number): MenuEntry[] => [
		{ label: t('renameEntry'), icon: <Pencil size={14} />, disabled: !editable, onSelect: () => void rename(s, step) },
		{ label: t('moveUp'), icon: <ArrowUp size={14} />, disabled: !editable || index === 0, onSelect: () => api().move(s.id, step.id, -1) },
		{ label: t('moveDown'), icon: <ArrowDown size={14} />, disabled: !editable || index === s.steps.length - 1, onSelect: () => api().move(s.id, step.id, 1) },
		'separator',
		{ label: t('deleteEntry'), icon: <Trash2 size={14} />, danger: true, disabled: !editable, onSelect: () => void remove(s, step) },
	]

	return (
		<>
			<div className="feature-toolbar">
				<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void addScenario()}>
					<Plus size={14} /> {t('newScenario')}
				</button>
				{selectedScenario && !selectedStep && (
					<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void addStep(selectedScenario)}>
						<Plus size={14} /> {t('step')}
					</button>
				)}
			</div>

			{simulating && state.scenarios.length > 0 && (
				<div className="hint">{t('activeMarked')}</div>
			)}

			{state.scenarios.length === 0 ? (
				<EmptyState icon={<Milestone size={18} />} title={t('noScenariosYet')}>
					{t('noScenariosText')}
				</EmptyState>
			) : (
				<div className={`feature-list${simulating ? ' simulating' : ''}`} role="tree" aria-label={t('scenarios')}>
					{state.scenarios.map((s, i) => {
						const isSelected = s.id === state.selectedScenario && state.selectedStep === null
						const isActive = simulating && s.id === state.activeScenario
						return (
							<div key={s.id} role="group">
								<div
									role="treeitem"
									aria-selected={isSelected}
									className={`feature-item${isSelected ? ' selected' : ''}${isActive ? ' active' : ''}`}
									onClick={() => !simulating && select(s)}
									onDoubleClick={() => editable && void rename(s)}
								>
									<Milestone size={14} className="feature-item-icon" />
									<span className="truncate feature-item-name">{s.name || t('unnamed')}</span>
									{isActive && <span className="active-dot" title={t('activeInSimulation')} />}
									<span onClick={(e) => e.stopPropagation()}>
										<MenuButton entries={() => scenarioMenu(s, i)} className="icon-btn small row-action" title={t('more')} align="right">
											<MoreHorizontal size={15} />
										</MenuButton>
									</span>
								</div>
								{s.steps.map((step, j) => {
									const stepSelected = s.id === state.selectedScenario && step.id === state.selectedStep
									const stepActive = simulating && isActive && step.id === state.activeStep
									return (
										<div
											key={step.id}
											role="treeitem"
											aria-selected={stepSelected}
											className={`feature-item step${stepSelected ? ' selected' : ''}${stepActive ? ' active' : ''}`}
											onClick={() => !simulating && select(s, step)}
											onDoubleClick={() => editable && void rename(s, step)}
										>
											<Footprints size={13} className="feature-item-icon" />
											<span className="truncate feature-item-name">{step.name || t('unnamed')}</span>
											{stepActive && <span className="active-dot" title={t('activeInSimulation')} />}
											<span onClick={(e) => e.stopPropagation()}>
												<MenuButton entries={() => stepMenu(s, step, j)} className="icon-btn small row-action" title={t('more')} align="right">
													<MoreHorizontal size={15} />
												</MenuButton>
											</span>
										</div>
									)
								})}
							</div>
						)
					})}
				</div>
			)}

			{selectedScenario && !simulating && (
				<ScenarioDetails key={`${selectedScenario.id}.${selectedStep?.id ?? ''}`} scenario={selectedScenario} step={selectedStep} editable={editable} />
			)}

			<section className="prop-group feature-settings">
				<h3>{t('duringSimulation')}</h3>
				<FieldRow label={t('showTexts')} stacked title={t('showTextsTitle')}>
					<select className="input select" aria-label={t('showTexts')} value={state.mode} onChange={(e) => api().setMode(e.target.value)}>
						{state.modes.map((m) => (
							<option key={m.id} value={m.id}>
								{scenarioModeLabel(m)}
							</option>
						))}
					</select>
				</FieldRow>
				<FieldRow label={t('pauseAtSteps')} inline title={t('pauseAtStepsTitle')}>
					<Switch checked={state.breakpoints} onChange={(v) => api().setBreakpoints(v)} />
				</FieldRow>
			</section>
		</>
	)
}

function ScenarioDetails({ scenario: s, step, editable }: { scenario: ScenarioInfo; step: ScenarioStepInfo | null; editable: boolean }) {
	const stepId = step?.id ?? -1
	const set = (key: string, value: string) => api().setProperty(s.id, stepId, key, value)
	const check = useCallback((script: string) => scenariosApi.check(s.id, stepId, script), [s.id, stepId])
	const bean = step ?? s
	const conditionHelp = (
		<p>
			<CodeText text={step ? t('conditionHelpStep') : t('conditionHelpScenario')} />
		</p>
	)
	return (
		<section className="prop-group feature-details">
			<h3 className="truncate">
				{step ? `${s.name} › ` : ''}
				{bean.name || t('unnamed')}
			</h3>
			<div className="hint subtle">
				{step ? t('stepsHighlight') : t('scenarioShown')}
			</div>
			<FieldRow label={t('description')} stacked>
				<TextArea value={bean.description} disabled={!editable} onCommit={(v) => set('description', v)} placeholder={t('descriptionPlaceholder')} />
			</FieldRow>
			<ScriptEditor
				label={t('condition')}
				title={t('conditionOf', bean.name)}
				value={bean.condition}
				readOnly={!editable}
				check={check}
				onCommit={(v) => set('condition', v)}
				placeholder={t('conditionPlaceholder')}
				help={conditionHelp}
				rows={3}
			/>
			{step && (
				<>
					<FieldRow label={t('highlightIds')} title={t('highlightIdsTitle')}>
						<TextField value={step.highlightIds} disabled={!editable} onCommit={(v) => set('highlightIds', v)} />
					</FieldRow>
					<ScriptEditor
						label={t('onEntry')}
						title={t('onEntryOf', step.name)}
						value={step.onEntry}
						readOnly={!editable}
						check={check}
						onCommit={(v) => set('onEntry', v)}
						rows={3}
					/>
					<ScriptEditor
						label={t('onExit')}
						title={t('onExitOf', step.name)}
						value={step.onExit}
						readOnly={!editable}
						check={check}
						onCommit={(v) => set('onExit', v)}
						rows={3}
					/>
				</>
			)}
		</section>
	)
}

/** ---- Use cases */

function Usecases({ state }: { state: ScenarioState }) {
	const { editable, simulating } = state
	const selected = state.usecases.find((u) => u.id === state.selectedUsecase) ?? null
	const recording = state.recording
	const canRun = !simulating && !recording

	const add = async () => {
		const name = await askName(t('newUseCase'), uniqueName(t('defaultUseCaseName'), state.usecases), t('create'))
		if (name) api().addUsecase(name)
	}

	const rename = async (u: UsecaseInfo) => {
		const name = await askName(t('renameUseCase'), u.name, t('rename'))
		if (name) api().setUsecaseProperty(u.id, 'name', name)
	}

	const duplicate = async (u: UsecaseInfo) => {
		const name = await askName(t('duplicateUseCase'), uniqueName(t('copyName', u.name), state.usecases), t('duplicate'))
		if (name) api().duplicateUsecase(u.id, name)
	}

	const remove = async (u: UsecaseInfo) => {
		const ok = await dialogs.confirm({ title: t('deleteUseCase'), message: t('deleteUseCaseQuestion', u.name), confirmLabel: t('delete'), danger: true })
		if (ok) api().deleteUsecase(u.id)
	}

	const record = async (u: UsecaseInfo) => {
		const [delay, between] = await api().recordingDefaults()
		const options = await dialogs.custom<RecordOptions>((done) => <RecordDialog usecase={u} defaults={{ realtime: false, delay, between }} done={done} />)
		if (options) api().startRecording(u.id, options.realtime, options.delay, options.between)
	}

	const menu = (u: UsecaseInfo): MenuEntry[] => [
		{ label: t('play'), icon: <Play size={14} />, disabled: !canRun, onSelect: () => api().runUsecase(u.id) },
		{ label: t('runTest'), icon: <FlaskConical size={14} />, disabled: !canRun || !u.hasTest, onSelect: () => api().runUsecaseTests(u.id) },
		{ label: t('recordEntry'), icon: <Circle size={14} />, disabled: !editable || !!recording, onSelect: () => void record(u) },
		'separator',
		{ label: t('renameEntry'), icon: <Pencil size={14} />, disabled: !editable, onSelect: () => void rename(u) },
		{ label: t('duplicateEntry'), icon: <Copy size={14} />, disabled: !editable, onSelect: () => void duplicate(u) },
		'separator',
		{ label: t('deleteEntry'), icon: <Trash2 size={14} />, danger: true, disabled: !editable, onSelect: () => void remove(u) },
	]

	return (
		<>
			<div className="feature-toolbar">
				<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void add()}>
					<Plus size={14} /> {t('newUseCase')}
				</button>
				<button
					type="button"
					className="btn btn-sm"
					disabled={!canRun || !state.usecases.some((u) => u.hasTest)}
					onClick={() => api().runUsecaseTests(-1)}
					title={t('runAllUseCaseTests')}
				>
					<FlaskConical size={13} /> {t('testAll')}
				</button>
			</div>

			{recording && <RecordingCard state={state} />}
			{simulating && !recording && state.usecases.length > 0 && (
				<div className="hint">{t('stopToEditUseCases')}</div>
			)}

			{state.usecases.length === 0 ? (
				<EmptyState icon={<Clapperboard size={18} />} title={t('noUseCasesYet')}>
					{t('noUseCasesText')}
				</EmptyState>
			) : (
				<div className="feature-list" role="listbox" aria-label={t('useCases')}>
					{state.usecases.map((u) => (
						<div
							key={u.id}
							role="option"
							aria-selected={u.id === selected?.id}
							className={`feature-item${u.id === selected?.id ? ' selected' : ''}`}
							onClick={() => api().selectUsecase(u.id === selected?.id ? -1 : u.id)}
							onDoubleClick={() => editable && void rename(u)}
						>
							<Clapperboard size={14} className="feature-item-icon" />
							<span className="truncate feature-item-name">{u.name || t('unnamed')}</span>
							{u.hasTest && <FlaskConical size={12} className="feature-item-icon" aria-label={t('hasTest')} />}
							<button
								type="button"
								className="icon-btn small row-action"
								title={t('playInSimulation')}
								disabled={!canRun}
								onClick={(e) => {
									e.stopPropagation()
									api().runUsecase(u.id)
								}}
							>
								<Play size={13} />
							</button>
							<span onClick={(e) => e.stopPropagation()}>
								<MenuButton entries={() => menu(u)} className="icon-btn small row-action" title={t('more')} align="right">
									<MoreHorizontal size={15} />
								</MenuButton>
							</span>
						</div>
					))}
				</div>
			)}

			{selected && <UsecaseDetails key={selected.id} usecase={selected} editable={editable} onRecord={() => void record(selected)} canRecord={editable && !recording} />}
		</>
	)
}

function UsecaseDetails({ usecase: u, editable, onRecord, canRecord }: { usecase: UsecaseInfo; editable: boolean; onRecord: () => void; canRecord: boolean }) {
	const set = (key: string, value: string) => api().setUsecaseProperty(u.id, key, value)
	const check = useCallback((script: string) => scenariosApi.checkUsecase(u.id, script), [u.id])
	return (
		<section className="prop-group feature-details">
			<h3 className="truncate">{u.name || t('unnamed')}</h3>
			<FieldRow label={t('description')} stacked>
				<TextArea value={u.description} disabled={!editable} onCommit={(v) => set('description', v)} />
			</FieldRow>
			<ScriptEditor
				label={t('actions')}
				title={t('actionsOf', u.name)}
				value={u.execScript}
				readOnly={!editable}
				check={check}
				onCommit={(v) => set('execScript', v)}
				placeholder={t('actionsPlaceholder')}
				help={<p>{t('actionsHelp')}</p>}
				rows={6}
			/>
			<button type="button" className="btn btn-sm record-btn" disabled={!canRecord} onClick={onRecord}>
				<Circle size={12} className="record-dot" /> {t('recordActions')}
			</button>
			<ScriptEditor
				label={t('test')}
				title={t('testOf', u.name)}
				value={u.testScript}
				readOnly={!editable}
				check={check}
				onCommit={(v) => set('testScript', v)}
				placeholder={t('testPlaceholder')}
				rows={4}
			/>
		</section>
	)
}

interface RecordOptions {
	realtime: boolean
	delay: number
	between: number
}

/** Recording options (desktop: `RecordUsecasePanel`). */
function RecordDialog({ usecase, defaults, done }: { usecase: UsecaseInfo; defaults: RecordOptions; done: (o: RecordOptions | null) => void }) {
	const [options, setOptions] = useState(defaults)
	return (
		<DialogFrame title={t('recordTitle', usecase.name)} onCancel={() => done(null)}>
			<div className="dialog-body record-dialog">
				<p className="record-intro">{t('recordIntro')}</p>
				<FieldRow label={t('realtime')} inline title={t('realtimeTitle')}>
					<Switch checked={options.realtime} onChange={(realtime) => setOptions({ ...options, realtime })} />
				</FieldRow>
				<FieldRow label={t('pressDelay')}>
					<NumberField value={options.delay} min={1} onCommit={(delay) => setOptions({ ...options, delay })} />
				</FieldRow>
				<FieldRow label={t('betweenActions')}>
					<NumberField value={options.between} min={1} disabled={options.realtime} onCommit={(between) => setOptions({ ...options, between })} />
				</FieldRow>
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn" onClick={() => done(null)}>
					{t('cancel')}
				</button>
				<button type="button" className="btn btn-primary" autoFocus onClick={() => done(options)}>
					<Circle size={12} className="record-dot" /> {t('startRecording')}
				</button>
			</div>
		</DialogFrame>
	)
}

function RecordingCard({ state }: { state: ScenarioState }) {
	const recording = state.recording!
	const usecase = state.usecases.find((u) => u.id === recording.usecaseId)
	const statements = recording.log ? recording.log.split('\n').length : 0
	return (
		<div className={`recording-card${recording.active ? ' active' : ''}`}>
			<div className="recording-head">
				<span className={`record-dot big${recording.active ? ' blinking' : ''}`} />
				<div className="recording-title">
					<strong className="truncate">{recording.active ? t('recording') : t('recordingStopped')}</strong>
					<span className="truncate">
						{usecase?.name} · {t('actionCount', statements)}
					</span>
				</div>
				{recording.active && (
					<button type="button" className="btn btn-sm" onClick={() => api().stopRecording()}>
						<Square size={11} /> {t('stop')}
					</button>
				)}
			</div>
			{recording.active && statements === 0 && <div className="recording-tip">{t('recordingTip')}</div>}
			{recording.log && <pre className="recording-log">{recording.log}</pre>}
			{!recording.active && (
				<div className="recording-actions">
					<button type="button" className="btn btn-sm" onClick={() => api().discardRecording()}>
						{t('discard')}
					</button>
					<button type="button" className="btn btn-sm btn-primary" disabled={statements === 0} onClick={() => api().saveRecording()}>
						{t('saveAsActions')}
					</button>
				</div>
			)}
		</div>
	)
}

function askName(title: string, initial: string, confirmLabel: string): Promise<string | null> {
	return dialogs
		.prompt({ title, label: t('name'), initial, confirmLabel, validate: (v) => (v.trim() ? null : t('pleaseEnterName')) })
		.then((v) => v?.trim() || null)
}
