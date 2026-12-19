// Typed access to the Kotlin `WebSimulation` API (simulation options and view toggles).
import { engine } from '../../../core/engine'
import { useQuery } from '../../hooks'

export type SimulationOption =
	| 'deepSimulation'
	| 'pauseOnIssue'
	| 'softBreakpoints'
	| 'simulationTime'
	| 'interactiveDelay'
	| 'oscilloscope'
	| 'animation'
	| 'scenarioBreakpoints'

export interface Choice {
	id: string
	label: string
}

export interface SimulationState {
	options: Record<SimulationOption, { checked: boolean; enabled: boolean }>
	noise: string
	noiseChoices: Choice[]
	conflict: string
	conflictChoices: Choice[]
	scenarioMode: string
	scenarioModes: Choice[]
	/** An analog circuit is open (current flow animation) */
	analog: boolean
	currentFlow: { speed: number; turbo: boolean; min: number; max: number }
	/** The simulated time in nanoseconds while simulating, otherwise null */
	time: number | null
	canResetTime: boolean
	/** The simulated circuit (or one of its sub-circuits) has Breakpoint parts */
	breakpointParts: boolean
	/** Comma-separated IDs of the selected components */
	selectedIds: string
	/**
	 * While simulating: the interactive parts that Tab goes through, the index of the one with the keyboard focus
	 * (-1 for none), its name and its state: "on", "off", the value of a wider input, or null if unknown
	 */
	parts: { count: number; focused: number; label: string | null; state: string | null }
}

const api = () => engine.api.simulation

/** The simulation state of the open circuit, kept up to date (`undefined` until loaded). */
export function useSimulationState() {
	return useQuery<SimulationState | null>('simulation.state')
}

/** Set once the user turned signal animations on themselves, which then also applies under reduced motion. */
const ANIMATE_KEY = 'antares.animateSignals'

export const simulationApi = {
	/** The latest simulation state, available while a circuit canvas (and so `SimulationStatus`) is shown. */
	current: (): SimulationState | null => engine.value<SimulationState | null>(['simulation', 'state']) ?? null,
	toggle: (option: SimulationOption) => {
		if (option === 'animation') {
			try {
				if (simulationApi.current()?.options.animation.checked) localStorage.removeItem(ANIMATE_KEY)
				else localStorage.setItem(ANIMATE_KEY, 'on')
			} catch {
				// Storage unavailable
			}
		}
		return api().toggle(option)
	},
	setNoise: (id: string) => api().setNoise(id),
	setConflictBehaviour: (id: string) => api().setConflictBehaviour(id),
	setScenarioMode: (id: string) => api().setScenarioMode(id),
	setCurrentFlow: (speed: number, turbo: boolean) => api().setCurrentFlow(speed, turbo),
	/** Returns an error message, or an empty string on success. */
	resetExecutionTime: (): Promise<string> => api().resetExecutionTime(),
	/** Gives the keyboard focus to the interactive part with [index], or takes it away with -1. */
	focusPart: (index: number) => api().focusPart(index),
	/** Presses or releases the focused part, like Enter does. */
	operatePart: (down: boolean) => api().operatePart(down),
}

/** Starts without animated signal changes when the system asks for reduced motion, unless the user turned them on. */
export async function applyReducedMotion() {
	if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
	try {
		if (localStorage.getItem(ANIMATE_KEY) === 'on') return
	} catch {
		// Storage unavailable: use the reduced-motion default
	}
	const state = JSON.parse(await api().state()) as SimulationState | null
	if (state?.options.animation.checked) await api().toggle('animation')
}
