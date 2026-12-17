// Simulation options (desktop: "Simulation" menu of GraphMenuBarBuilder/AntaresMenuBarBuilder), view toggles
// (oscilloscope, animation), component IDs, the simulation time and the analog current flow speed.
import { useState } from 'react'
import { Clock3, Hash } from 'lucide-react'
import { engine } from '../../../core/engine'
import type { EditorState } from '../../../core/types'
import { DialogFrame, dialogs } from '../../Dialogs'
import type { MenuEntry } from '../../Menu'
import { appMenuContributions, canvasContextActions, canvasOverlays, register, type DocumentEditorProps } from '../registry'
import { simulationApi, useSimulationState, type Choice, type SimulationOption, type SimulationState } from './api'
import './simulation.css'

const circuitOpen = (state: EditorState) => !!state.circuit && !state.document

/** A checkable menu entry for a simulation option, toggled by [onSelect]. */
function option(sim: SimulationState, id: SimulationOption, label: string, onSelect = () => void simulationApi.toggle(id)): MenuEntry {
	const o = sim.options[id]
	return { label, checked: o.checked, disabled: !o.enabled, onSelect }
}

/** A heading followed by one checkable entry per choice, like a desktop radio button menu. */
function choices(heading: string, list: Choice[], current: string, select: (id: string) => void, label = (c: Choice) => c.label): MenuEntry[] {
	return ['separator', { heading }, ...list.map((c): MenuEntry => ({ label: label(c), checked: c.id === current, onSelect: () => select(c.id) }))]
}

const noiseLabels: Record<string, string> = {
	'execution.noiseGenerator.none': 'No noise',
	'execution.noiseGenerator.random': 'Random noise',
}

/** Shows or hides the oscilloscope; a shown one is brought into view, as it is wider than most windows. */
async function toggleOscilloscope(sim: SimulationState) {
	const show = !sim.options.oscilloscope.checked
	await simulationApi.toggle('oscilloscope')
	if (show) engine.zoomToFit()
}

async function resetExecutionTime() {
	const error = await simulationApi.resetExecutionTime()
	if (error) engine.message('info', 'Reset execution time', error)
}

register(appMenuContributions.simulate, (c) => c.id, {
	id: 'simulation-options',
	entries: (state) => {
		const sim = circuitOpen(state) ? simulationApi.current() : null
		if (!sim) return []
		return [
			option(sim, 'deepSimulation', 'Deep simulation'),
			option(sim, 'pauseOnIssue', 'Pause on issue'),
			option(sim, 'softBreakpoints', 'Soft breakpoints'),
			option(sim, 'scenarioBreakpoints', 'Scenario breakpoints'),
			...choices('On signal conflict', sim.conflictChoices, sim.conflict, simulationApi.setConflictBehaviour),
			...choices('Noise', sim.noiseChoices, sim.noise, simulationApi.setNoise, (c) => noiseLabels[c.id] ?? c.label),
			...choices('Show scenario texts', sim.scenarioModes, sim.scenarioMode, simulationApi.setScenarioMode),
			'separator',
			{ heading: 'Analysis tools' },
			option(sim, 'simulationTime', 'Show simulation time'),
			option(sim, 'interactiveDelay', 'Interactive propagation delay'),
			{ label: 'Reset execution time', icon: <Clock3 size={15} />, disabled: !sim.canResetTime, onSelect: () => void resetExecutionTime() },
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
			option(sim, 'oscilloscope', state.mode === 'edit' ? 'Show oscilloscope' : 'Show oscilloscope (while editing)', () =>
				void toggleOscilloscope(sim),
			),
			option(sim, 'animation', 'Animate signal changes'),
			{ label: 'Show component IDs…', icon: <Hash size={15} />, disabled: !sim.selectedIds, onSelect: () => void showIds() },
		]
	},
})

register(canvasContextActions, (c) => c.id, {
	id: 'display-ids',
	entries: (state) =>
		state.selectionCount > 0 ? [{ label: 'Show component IDs…', icon: <Hash size={15} />, onSelect: () => void showIds() }] : [],
})

/** Shows the IDs of the selected components (desktop: `DisplayIdsAction`). */
function showIds() {
	const ids = simulationApi.current()?.selectedIds
	if (!ids) return
	return dialogs.custom<null>((done) => <IdsDialog ids={ids} onClose={() => done(null)} />)
}

function IdsDialog({ ids, onClose }: { ids: string; onClose: () => void }) {
	const [copied, setCopied] = useState(false)
	const copy = async () => {
		await navigator.clipboard.writeText(ids)
		setCopied(true)
		window.setTimeout(onClose, 400)
	}
	return (
		<DialogFrame title="Selected component IDs" onCancel={onClose}>
			<div className="dialog-body">
				<textarea className="input sim-ids" readOnly value={ids} rows={4} onFocus={(e) => e.currentTarget.select()} />
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn" onClick={() => void copy()}>
					{copied ? 'Copied' : 'Copy to clipboard'}
				</button>
				<button type="button" className="btn btn-primary" autoFocus onClick={onClose}>
					Close
				</button>
			</div>
		</DialogFrame>
	)
}

/**
 * Simulation time and analog current flow speed, at the bottom left of the canvas while simulating.
 * Also keeps `simulation.state` watched while a circuit is shown, for the menus (see `simulationApi.current`).
 */
function SimulationStatus({ state }: DocumentEditorProps) {
	const sim = useSimulationState()
	if (state.mode !== 'simulate' || !circuitOpen(state) || !sim) return null
	const showTime = sim.options.simulationTime.checked && !!sim.time
	if (!showTime && !sim.analog) return null
	return (
		<div className="canvas-overlay sim-status-overlay">
			{showTime && (
				<div className="sim-status" title="Simulation time">
					<Clock3 size={13} />
					<span className="sim-time">{sim.time?.replace(/_/g, '\u2009')}</span>
				</div>
			)}
			{sim.analog && <CurrentFlow flow={sim.currentFlow} />}
		</div>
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
				<span>Current speed</span>
				<input type="range" min={flow.min} max={flow.max} value={Math.min(speed, flow.max)} onChange={(e) => set(Number(e.target.value), turbo)} />
			</label>
			<label className="sim-turbo" title="× 1,000 for small currents">
				<input type="checkbox" checked={turbo} onChange={(e) => set(speed, e.target.checked)} />
				Turbo
			</label>
		</div>
	)
}

register(canvasOverlays, (o) => o.id, { id: 'simulation-status', component: SimulationStatus })
