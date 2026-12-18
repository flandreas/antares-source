// Typed access to the Kotlin `WebAnalysis` API (unconnected ports, issues, log, statistics, tunnels, hierarchy).
import { engine } from '../../../core/engine'
import { useQuery } from '../../hooks'

export type UnconnectedScope = 'circuit' | 'project'
export type UnconnectedType = 'inputs' | 'outputs' | 'all'

export interface Issue {
	index: number
	severity: 'warning' | 'error'
	name: string
	description: string | null
	origin: string
	context: string | null
	canOpen: boolean
}

export interface ProbeLog {
	columns: string[]
	rows: { time: number; values: string[] }[]
	/** Whether older rows were left out */
	truncated: boolean
}

export interface StatisticsEntry {
	name: string
	count: number
	subCircuit: boolean
	scripted: boolean
}

export interface Statistics {
	circuit: string
	/** Components placed directly in the circuit */
	immediate: StatisticsEntry[]
	/** Components of all levels, scripted sub-circuits counted as one */
	flat: StatisticsEntry[]
	/** Components of all levels, including the inside of scripted sub-circuits */
	deep: StatisticsEntry[]
	/** The number of nets (sets of connected wires) for each scope */
	nets: { immediate: number; flat: number; deep: number }
}

export interface TunnelUsage {
	circuit: string
	circuitName: string
	inFlow: boolean
	outFlow: boolean
	inOut: boolean
}

export interface GlobalTunnel {
	name: string
	usages: TunnelUsage[]
}

export interface HierarchyNode {
	/** IDs of the sub-circuit components from the root, joined by "/" */
	path: string
	id: number
	/** The label of the sub-circuit component and the circuit's name */
	name: string
	circuit: string
	hasChildren: boolean
}

const api = () => engine.api.analysis
const parse = <T,>(json: string): T => JSON.parse(json) as T

/** The simulation's issues, kept up to date; undefined until loaded. */
export function useIssues(): Issue[] | undefined {
	return useQuery<Issue[]>('analysis.issues')
}

/** The values logged by probes, kept up to date; undefined until loaded. */
export function useProbeLog(): ProbeLog | null | undefined {
	return useQuery<ProbeLog | null>('analysis.log')
}

export const analysisApi = {
	/** Posts unconnected ports as issues; returns their number. */
	unconnected(scope: UnconnectedScope, type: UnconnectedType): Promise<number> {
		return api().unconnected(scope, type)
	},

	openIssue(index: number) {
		void api().openIssue(index)
	},

	clearIssues() {
		void api().clearIssues()
	},

	clearLog() {
		void api().clearLog()
	},

	async statistics(): Promise<Statistics | null> {
		return parse<Statistics | null>(await api().statistics())
	},

	/** The longest propagation delay through the open circuit, or -1 if undefined. */
	propagationDelay(): Promise<number> {
		return api().propagationDelay()
	},

	async globalTunnels(): Promise<GlobalTunnel[]> {
		return parse<GlobalTunnel[]>(await api().globalTunnels())
	},

	/** The sub-circuits in the node at [path] ("" for the circuit itself), or null without circuit. */
	async hierarchy(path: string): Promise<HierarchyNode[] | null> {
		return parse<HierarchyNode[] | null>(await api().hierarchy(path))
	},

	async hierarchyRootName(): Promise<string | null> {
		return (await api().hierarchyRootName()) ?? null
	},

	navigateHierarchy(path: string) {
		void api().navigateHierarchy(path)
	},

	openHierarchyInSideView(path: string) {
		void api().openHierarchyInSideView(path)
	},
}
