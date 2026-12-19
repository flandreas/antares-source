// Simulation options, floating settings popover attached to the simulation bar, view toggles
// (oscilloscope, animation), component IDs, the simulation time and the analog current flow speed.
import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react'
import { createPortal } from 'react-dom'
import { Clock3, Hash, RotateCcw, SlidersHorizontal, X } from 'lucide-react'
import { engine } from '../../../core/engine'
import type { EditorState } from '../../../core/types'
import { DialogFrame, dialogs } from '../../Dialogs'
import { registerOpenMenu, type MenuEntry } from '../../Menu'
import { appMenuContributions, canvasOverlays, register, shortcutDocs, type DocumentEditorProps } from '../registry'
import { matches } from '../../commands'
import { isTypingTarget } from '../../hooks'
import { simulationApi, useSimulationState, type Choice, type SimulationOption, type SimulationState } from './api'
import { t } from '../../../i18n/en/simulation'
import { locale } from '../../../i18n'
import './simulation.css'

const circuitOpen = (state: EditorState) => !!state.circuit && !state.document

/**
 * Labels and explanations for simulation speed levels (0–100), matching the engine's speed categories (Explore,
 * Observe, Use). No speed runs ahead of real time; higher speeds compute more per frame, so large circuits keep up.
 */
export function speedMeta(speed: number): { label: string; summary: string } {
	if (speed <= 33) {
		return { label: t('speedSlow'), summary: t('speedSlowSummary') }
	}
	if (speed <= 66) {
		return { label: t('speedNormal'), summary: t('speedNormalSummary') }
	}
	return { label: t('speedFast'), summary: t('speedFastSummary') }
}

/** The lowest speed offered: animations stop at 0 (see the Kotlin `AntaresWebEditor.MIN_SPEED`). */
export const MIN_SPEED = 10

/** Explains the speed levels, for the speed slider's tooltip. */
export const speedTooltip = () => t('speedTooltip')

/** Store controlling whether the simulation settings popover is open. */
let settingsOpen = false
const settingsListeners = new Set<() => void>()
const emitSettings = () => settingsListeners.forEach((l) => l())

export const simulationSettings = {
	open: () => {
		if (settingsOpen) return
		settingsOpen = true
		emitSettings()
	},
	close: () => {
		if (!settingsOpen) return
		settingsOpen = false
		emitSettings()
	},
	toggle: () => {
		settingsOpen = !settingsOpen
		emitSettings()
	},
}

function useSimulationSettingsOpen(): boolean {
	return useSyncExternalStore(
		(l) => {
			settingsListeners.add(l)
			return () => settingsListeners.delete(l)
		},
		() => settingsOpen,
	)
}

// Not Mod+Shift+O/B: those open the bookmarks manager and bar in Chrome, Firefox and Safari
const OSCILLOSCOPE_SHORTCUT = 'Alt+Shift+O'
const SOFT_BREAKPOINTS_SHORTCUT = 'Alt+Shift+B'

/** A checkable menu entry for a simulation option, toggled by [onSelect]. */
function option(
	sim: SimulationState,
	id: SimulationOption,
	label: string,
	onSelect = () => void simulationApi.toggle(id),
	shortcut?: string,
): MenuEntry {
	const o = sim.options[id]
	return { label, checked: o.checked, disabled: !o.enabled, onSelect, shortcut }
}

/** A heading followed by one checkable entry per choice, for command palette search. */
function choices(heading: string, list: Choice[], current: string, select: (id: string) => void, label = (c: Choice) => c.label): MenuEntry[] {
	return ['separator', { heading }, ...list.map((c): MenuEntry => ({ label: label(c), checked: c.id === current, onSelect: () => select(c.id) }))]
}

/** The engine's speed categories under the names of the speed slider. */
const speedNames: Record<string, 'slow' | 'normal' | 'fast'> = { Explore: 'slow', Observe: 'normal', Use: 'fast' }

/** "With speed 'Observe' or slower" in the slider's terms: "At normal speed or slower". */
export function scenarioModeLabel(c: { id: string; label: string }): string {
	const speed = speedNames[/'(\w+)'/.exec(c.label)?.[1] ?? '']
	return c.id === 'speedLimitOrSlower' && speed ? t('speedOrSlower', speed) : c.label
}

const noiseLabel = (c: Choice) =>
	c.id === 'execution.noiseGenerator.none' ? t('noNoise') : c.id === 'execution.noiseGenerator.random' ? t('randomNoise') : c.label

/** Shows or hides the oscilloscope; a shown one is brought into view, as it is wider than most windows. */
async function toggleOscilloscope(sim: SimulationState) {
	const show = !sim.options.oscilloscope.checked
	await simulationApi.toggle('oscilloscope')
	if (show) engine.zoomToFit()
}

async function resetExecutionTime() {
	const error = await simulationApi.resetExecutionTime()
	if (error) engine.message('info', t('resetExecutionTime'), error)
}

/** All individual simulation option commands, indexed by the command palette (⌘K). */
export function simulationPaletteEntries(state: EditorState): MenuEntry[] {
	const sim = circuitOpen(state) ? simulationApi.current() : null
	if (!sim) return []
	return [
		{ heading: t('execution') },
		option(sim, 'deepSimulation', t('deepSimulation')),
		option(sim, 'interactiveDelay', t('interactiveDelay')),
		...choices(t('onSignalConflict'), sim.conflictChoices, sim.conflict, simulationApi.setConflictBehaviour),
		...choices(t('noise'), sim.noiseChoices, sim.noise, simulationApi.setNoise, noiseLabel),
		'separator',
		{ heading: t('display') },
		option(sim, 'simulationTime', t('showSimulationTime')),
		...choices(t('showScenarioTexts'), sim.scenarioModes, sim.scenarioMode, simulationApi.setScenarioMode, scenarioModeLabel),
		'separator',
		{ heading: t('breakpoints') },
		option(sim, 'pauseOnIssue', t('pauseOnIssue')),
		option(sim, 'softBreakpoints', t('softBreakpointsEntry'), undefined, SOFT_BREAKPOINTS_SHORTCUT),
		option(sim, 'scenarioBreakpoints', t('scenarioBreakpoints')),
	]
}

// Shortcuts for the oscilloscope and soft breakpoints, which are toggled often while debugging
const onKey = (e: KeyboardEvent) => {
	const oscilloscope = matches(e, OSCILLOSCOPE_SHORTCUT)
	if ((!oscilloscope && !matches(e, SOFT_BREAKPOINTS_SHORTCUT)) || isTypingTarget(e.target)) return
	if (document.querySelector('.dialog-backdrop, .projects-home')) return
	e.preventDefault()
	const sim = circuitOpen(engine.state) ? simulationApi.current() : null
	if (!sim) return
	const id: SimulationOption = oscilloscope ? 'oscilloscope' : 'softBreakpoints'
	if (!sim.options[id].enabled) {
		if (oscilloscope && engine.state.mode === 'simulate') engine.message('info', '', t('stopToToggleOscilloscope'))
		return
	}
	if (oscilloscope) void toggleOscilloscope(sim)
	else {
		const on = !sim.options.softBreakpoints.checked
		void simulationApi.toggle(id)
		engine.message('info', '', on ? t('softBreakpointsOn') : t('softBreakpointsOff'))
	}
}
window.addEventListener('keydown', onKey)
import.meta.hot?.dispose(() => window.removeEventListener('keydown', onKey))

// Groups are names the shortcuts dialog translates; labels are getters, looked up when shown
register(
	shortcutDocs,
	(d) => `${d.group}/${d.keys}`,
	{
		group: 'Simulation',
		get label() {
			return t('shortcutOscilloscope')
		},
		keys: OSCILLOSCOPE_SHORTCUT,
	},
	{
		group: 'Simulation',
		get label() {
			return t('shortcutSoftBreakpoints')
		},
		keys: SOFT_BREAKPOINTS_SHORTCUT,
	},
)

register(appMenuContributions.simulate, (c) => c.id, {
	id: 'simulation-options',
	entries: (state) => {
		const sim = circuitOpen(state) ? simulationApi.current() : null
		if (!sim) return []
		return [
			{
				label: t('settingsMenu'),
				icon: <SlidersHorizontal size={15} />,
				onSelect: () => simulationSettings.open(),
			},
			{
				label: t('resetExecutionTime'),
				icon: <Clock3 size={15} />,
				disabled: !sim.canResetTime,
				onSelect: () => void resetExecutionTime(),
			},
		]
	},
})

register(appMenuContributions.view, (c) => c.id, {
	id: 'simulation-view',
	entries: (state) => {
		const sim = circuitOpen(state) ? simulationApi.current() : null
		if (!sim) return []
		return [
			// The oscilloscope is part of the circuit, so it can only be added or removed while editing
			option(
				sim,
				'oscilloscope',
				state.mode === 'edit' ? t('showOscilloscope') : t('showOscilloscopeWhileEditing'),
				() => void toggleOscilloscope(sim),
				OSCILLOSCOPE_SHORTCUT,
			),
			option(sim, 'animation', t('animate')),
			{ label: t('showIds'), icon: <Hash size={15} />, disabled: !sim.selectedIds, onSelect: () => void showIds() },
		]
	},
})

/** Shows the IDs of the selected components (desktop: `DisplayIdsAction`). */
function showIds() {
	const ids = simulationApi.current()?.selectedIds
	if (!ids) return
	return dialogs.custom<null>((done) => <IdsDialog ids={ids} onClose={() => done(null)} />, 'component-ids')
}

function IdsDialog({ ids, onClose }: { ids: string; onClose: () => void }) {
	const [copied, setCopied] = useState(false)
	const copy = async () => {
		await navigator.clipboard.writeText(ids)
		setCopied(true)
		window.setTimeout(onClose, 400)
	}
	return (
		<DialogFrame title={t('idsTitle')} onCancel={onClose}>
			<div className="dialog-body">
				<textarea className="input sim-ids" readOnly value={ids} rows={4} onFocus={(e) => e.currentTarget.select()} />
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn" onClick={() => void copy()}>
					{copied ? t('copied') : t('copyToClipboard')}
				</button>
				<button type="button" className="btn btn-primary" autoFocus onClick={onClose}>
					{t('close')}
				</button>
			</div>
		</DialogFrame>
	)
}

/**
 * Simulation status overlay, settings trigger attached to the floating simulation bar, and settings popover.
 * Also keeps `simulation.state` watched while a circuit is shown, for the menus and command palette.
 */
function SimulationStatus({ state }: DocumentEditorProps) {
	const sim = useSimulationState()
	const open = useSimulationSettingsOpen()
	const triggerRef = useRef<HTMLButtonElement>(null)
	const [simBarEl, setSimBarEl] = useState<HTMLElement | null>(null)
	const isCircuit = circuitOpen(state)
	const simulating = state.mode === 'simulate' && isCircuit

	// Close the settings popover if the circuit closes
	useEffect(() => {
		if (!isCircuit && open) simulationSettings.close()
	}, [isCircuit, open])

	// Attach the settings trigger button to the floating `.sim-bar` while simulating
	useLayoutEffect(() => {
		if (!simulating) {
			setSimBarEl(null)
			return
		}
		const bar = document.querySelector<HTMLElement>('.canvas-area .sim-bar')
		setSimBarEl(bar)
	}, [simulating, state.circuit?.uuid])

	if (!isCircuit || !sim) return null
	const showTime = simulating && sim.options.simulationTime.checked && sim.time !== null
	const showStatus = simulating && (showTime || sim.analog)

	return (
		<>
			{simBarEl &&
				createPortal(
					<>
						<span className="sim-bar-divider" />
						<button
							ref={triggerRef}
							type="button"
							className={`icon-btn sim-settings-trigger${open ? ' pressed' : ''}`}
							aria-label={t('settings')}
							aria-haspopup="dialog"
							aria-expanded={open}
							title={t('settings')}
							onClick={() => simulationSettings.toggle()}
						>
							<SlidersHorizontal size={15} />
						</button>
					</>,
					simBarEl,
				)}
			{open && (
				<SimulationSettingsPopover
					state={state}
					sim={sim}
					anchorRef={triggerRef}
					onClose={simulationSettings.close}
				/>
			)}
			{showStatus && (
				<div className="canvas-overlay sim-status-overlay">
					{showTime && (
						<div className="sim-status" title={t('simulationTime')}>
							<Clock3 size={13} />
							<span className="sim-time">{formatSimulationTime(sim.time ?? 0)}</span>
						</div>
					)}
					{sim.analog && <CurrentFlow flow={sim.currentFlow} />}
				</div>
			)}
		</>
	)
}

const TIME_UNITS: [number, string][] = [
	[1e9, 's'],
	[1e6, 'ms'],
	[1e3, 'µs'],
	[1, 'ns'],
]

/** [ns] nanoseconds in the largest unit that fits, with about three significant digits, e.g. "48 s", "1.25 ms". */
export function formatSimulationTime(ns: number): string {
	let i = TIME_UNITS.findIndex(([f]) => Math.abs(ns) >= f)
	if (i < 0) i = TIME_UNITS.length - 1
	// 999.6 ms is "1 s", not "1,000 ms"
	else if (i > 0 && Math.round(Math.abs(ns) / TIME_UNITS[i][0]) >= 1000) i--
	const [factor, unit] = TIME_UNITS[i]
	const value = ns / factor
	const digits = value >= 100 || factor === 1 ? 0 : value >= 10 ? 1 : 2
	const format = (timeFormats[digits] ??= new Intl.NumberFormat(locale, { maximumFractionDigits: digits }))
	return `${format.format(value)}\u202f${unit}`
}
const timeFormats: Intl.NumberFormat[] = []

function ToggleRow({
	label,
	checked,
	disabled,
	hint,
	title,
	onChange,
}: {
	label: string
	checked: boolean
	disabled?: boolean
	/** Why the setting is unavailable, shown while it is disabled */
	hint?: string
	/** What the setting does */
	title?: string
	onChange: () => void
}) {
	return (
		<label className={`sim-pop-row${disabled ? ' disabled' : ''}`} title={disabled ? hint : title}>
			<span className="sim-pop-label">
				{label}
				{disabled && hint && <span className="sim-pop-hint">{hint}</span>}
			</span>
			<span className="switch">
				<input type="checkbox" checked={checked} disabled={disabled} onChange={onChange} />
				<span className="switch-track" />
			</span>
		</label>
	)
}

function SimulationSettingsPopover({
	state,
	sim,
	anchorRef,
	onClose,
}: {
	state: EditorState
	sim: SimulationState
	anchorRef: React.RefObject<HTMLButtonElement | null>
	onClose: () => void
}) {
	const popRef = useRef<HTMLDivElement>(null)
	const [pos, setPos] = useState<{ left: number; top: number; maxHeight: number }>({
		left: 16,
		top: 56,
		maxHeight: Math.max(200, window.innerHeight - 72),
	})

	useLayoutEffect(() => registerOpenMenu(onClose), [onClose])

	useLayoutEffect(() => {
		const position = () => {
			const pop = popRef.current
			const width = pop ? Math.min(320, window.innerWidth - 16) : 300
			const topbar = document.querySelector('.topbar')?.getBoundingClientRect()
			const minTop = topbar && topbar.height > 0 ? Math.ceil(topbar.bottom) + 6 : 12
			const anchor = anchorRef.current?.getBoundingClientRect()
			let left: number
			let top: number
			if (anchor && anchor.width > 0) {
				left = anchor.right - width
				top = anchor.bottom + 8
			} else {
				const area = document.querySelector('.canvas-area')?.getBoundingClientRect()
				left = area ? area.left + (area.width - width) / 2 : (window.innerWidth - width) / 2
				top = minTop + 6
			}
			left = Math.max(8, Math.min(left, window.innerWidth - width - 8))
			top = Math.max(minTop, top)
			const statusbar = document.querySelector('.statusbar')?.getBoundingClientRect()
			const bottomReserve = statusbar && statusbar.height > 0 ? Math.ceil(statusbar.height) + 8 : 12
			const maxHeight = Math.max(180, window.innerHeight - top - bottomReserve)
			setPos({ left, top, maxHeight })
		}
		position()
		window.addEventListener('resize', position)
		return () => window.removeEventListener('resize', position)
	}, [anchorRef])

	useEffect(() => {
		const onPointer = (e: PointerEvent) => {
			const target = e.target as Node | null
			if (popRef.current?.contains(target)) return
			if (anchorRef.current?.contains(target)) return
			onClose()
		}
		const onKey = (e: KeyboardEvent) => {
			if (e.key === 'Escape') {
				e.preventDefault()
				e.stopPropagation()
				onClose()
				anchorRef.current?.focus({ preventScroll: true })
			}
		}
		window.addEventListener('pointerdown', onPointer, true)
		window.addEventListener('keydown', onKey, true)
		return () => {
			window.removeEventListener('pointerdown', onPointer, true)
			window.removeEventListener('keydown', onKey, true)
		}
	}, [anchorRef, onClose])

	const speed = speedMeta(state.speed)
	const opt = (id: SimulationOption) => sim.options[id]

	return createPortal(
		<div
			ref={popRef}
			className="sim-popover"
			role="dialog"
			aria-label={t('settings')}
			style={{ left: pos.left, top: pos.top, maxHeight: pos.maxHeight }}
		>
			<div className="sim-pop-header">
				<h3>{t('settings')}</h3>
				<button type="button" className="icon-btn small" onClick={onClose} aria-label={t('closeSettings')}>
					<X size={14} />
				</button>
			</div>
			<div className="sim-pop-body">
				<section className="sim-pop-section">
					<div className="sim-pop-speed-head">
						<h4>{t('speed')}</h4>
						<span className="pill">{speed.label}</span>
					</div>
					<label className="sim-pop-speed-control" title={speedTooltip()}>
						<input
							type="range"
							min={MIN_SPEED}
							max={100}
							value={state.speed}
							onChange={(e) => engine.setSpeed(Number(e.target.value))}
							aria-label={t('simulationSpeed')}
						/>
						<div className="sim-pop-speed-ticks" aria-hidden="true">
							<span>{t('speedSlow')}</span>
							<span>{t('speedNormal')}</span>
							<span>{t('speedFast')}</span>
						</div>
					</label>
					<p className="sim-pop-speed-desc">{speed.summary}</p>
				</section>

				<section className="sim-pop-section">
					<h4>{t('execution')}</h4>
					<ToggleRow
						label={t('deepSimulation')}
						checked={opt('deepSimulation').checked}
						disabled={!opt('deepSimulation').enabled}
						hint={t('atStartHint')}
						title={t('deepSimulationTitle')}
						onChange={() => void simulationApi.toggle('deepSimulation')}
					/>
					<ToggleRow
						label={t('interactiveDelay')}
						checked={opt('interactiveDelay').checked}
						disabled={!opt('interactiveDelay').enabled}
						title={t('interactiveDelayTitle')}
						onChange={() => void simulationApi.toggle('interactiveDelay')}
					/>
					<label className="sim-pop-select-row">
						<span className="sim-pop-label">{t('onSignalConflict')}</span>
						<select
							className="input select"
							value={sim.conflict}
							onChange={(e) => void simulationApi.setConflictBehaviour(e.target.value)}
						>
							{sim.conflictChoices.map((c) => (
								<option key={c.id} value={c.id}>
									{c.label}
								</option>
							))}
						</select>
					</label>
					<label className="sim-pop-select-row">
						<span className="sim-pop-label">{t('noise')}</span>
						<select className="input select" value={sim.noise} onChange={(e) => void simulationApi.setNoise(e.target.value)}>
							{sim.noiseChoices.map((c) => (
								<option key={c.id} value={c.id}>
									{noiseLabel(c)}
								</option>
							))}
						</select>
					</label>
					<button
						type="button"
						className="btn btn-sm sim-pop-reset"
						disabled={!sim.canResetTime}
						onClick={() => void resetExecutionTime()}
					>
						<RotateCcw size={13} /> {t('resetExecutionTime')}
					</button>
				</section>

				<section className="sim-pop-section">
					<h4>{t('display')}</h4>
					<ToggleRow
						label={t('animate')}
						checked={opt('animation').checked}
						disabled={!opt('animation').enabled}
						onChange={() => void simulationApi.toggle('animation')}
					/>
					<ToggleRow
						label={t('showSimulationTime')}
						checked={opt('simulationTime').checked}
						disabled={!opt('simulationTime').enabled}
						onChange={() => void simulationApi.toggle('simulationTime')}
					/>
					<ToggleRow
						label={t('oscilloscope')}
						checked={opt('oscilloscope').checked}
						disabled={!opt('oscilloscope').enabled}
						hint={t('oscilloscopeHint')}
						onChange={() => void toggleOscilloscope(sim)}
					/>
					<label className="sim-pop-select-row">
						<span className="sim-pop-label">{t('showScenarioTexts')}</span>
						<select
							className="input select"
							value={sim.scenarioMode}
							onChange={(e) => void simulationApi.setScenarioMode(e.target.value)}
						>
							{sim.scenarioModes.map((c) => (
								<option key={c.id} value={c.id}>
									{scenarioModeLabel(c)}
								</option>
							))}
						</select>
					</label>
				</section>

				<section className="sim-pop-section">
					<h4>{t('breakpoints')}</h4>
					<ToggleRow
						label={t('pauseOnIssue')}
						checked={opt('pauseOnIssue').checked}
						disabled={!opt('pauseOnIssue').enabled}
						hint={t('atStartHint')}
						title={t('pauseOnIssueTitle')}
						onChange={() => void simulationApi.toggle('pauseOnIssue')}
					/>
					<ToggleRow
						label={t('softBreakpoints')}
						checked={opt('softBreakpoints').checked}
						disabled={!opt('softBreakpoints').enabled}
						title={t('softBreakpointsTitle')}
						onChange={() => void simulationApi.toggle('softBreakpoints')}
					/>
					<ToggleRow
						label={t('scenarioBreakpoints')}
						checked={opt('scenarioBreakpoints').checked}
						disabled={!opt('scenarioBreakpoints').enabled}
						title={t('scenarioBreakpointsTitle')}
						onChange={() => void simulationApi.toggle('scenarioBreakpoints')}
					/>
				</section>
			</div>
		</div>,
		document.body,
	)
}

/** Current flow speed controls; shows the user's input until the engine reports it, so the slider doesn't jump back. */
function CurrentFlow({ flow }: { flow: SimulationState['currentFlow'] }) {
	const [pending, setPending] = useState<{ speed: number; turbo: boolean } | null>(null)
	if (pending && pending.speed === flow.speed && pending.turbo === flow.turbo) setPending(null)
	const { speed, turbo } = pending ?? flow
	const set = (value: number, turbo: boolean) => {
		// Kotlin clamps the speed to this range, so the pending value matches what it reports
		const speed = Math.min(Math.max(value, flow.min), flow.max)
		setPending({ speed, turbo })
		void simulationApi.setCurrentFlow(speed, turbo)
	}
	return (
		<div className="sim-status">
			<label className="sim-flow">
				<span>{t('currentSpeed')}</span>
				<input type="range" min={flow.min} max={flow.max} value={Math.min(speed, flow.max)} onChange={(e) => set(Number(e.target.value), turbo)} />
			</label>
			<label className="sim-turbo" title={t('turboTitle')}>
				<input type="checkbox" checked={turbo} onChange={(e) => set(speed, e.target.checked)} />
				{t('turbo')}
			</label>
		</div>
	)
}

register(canvasOverlays, (o) => o.id, { id: 'simulation-status', component: SimulationStatus })
