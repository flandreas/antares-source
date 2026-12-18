import { formatNumber, translator, type Catalog } from '..'

const count = (n: number, one: string, other: string) => (n === 1 ? `1 ${one}` : `${formatNumber(n)} ${other}`)

export const en = {
	close: 'Close',
	// Find unconnected ports
	findUnconnectedTitle: 'Find unconnected ports',
	searchIn: 'Search in',
	scopeCircuit: (name: string) => `Circuit “${name}”`,
	scopeProject: 'Whole project',
	lookFor: 'Look for',
	typeInputs: 'Inputs',
	typeInputsDescription: 'Component inputs without a wire.',
	typeOutputs: 'Outputs',
	typeOutputsDescription: 'Component outputs without a wire.',
	typeAll: 'All',
	typeAllDescription: 'All unconnected pins, plus tunnels without counterpart or name and wires with an open end.',
	nothingFoundProject: 'Nothing found – all circuits are fully connected.',
	nothingFoundCircuit: 'Nothing found – the circuit is fully connected.',
	find: 'Find',
	// Statistics
	tabImmediate: 'Immediate',
	tabImmediateDescription: 'Components placed directly in this circuit.',
	tabFlat: 'Flat',
	tabFlatDescription: 'Components on all levels of sub-circuits; sub-circuits that are implemented by a script count as one component.',
	tabDeep: 'Deep',
	tabDeepDescription: 'Components on all levels, including the insides of scripted sub-circuits.',
	statisticsOf: (circuit: string) => `Statistics of “${circuit}”`,
	statisticsTable: (tab: string) => `${tab} statistics`,
	circuitEmpty: 'The circuit is empty.',
	subCircuit: 'Sub-circuit',
	statisticsSummary: (components: number, kinds: number, nets: number) =>
		`${count(components, 'component', 'components')} · ${count(kinds, 'kind', 'kinds')} · ${count(nets, 'net', 'nets')}`,
	// Propagation delay
	propagationDelay: 'Propagation delay',
	delayUndefined: (circuit: string) =>
		`The propagation delay of “${circuit}” cannot be calculated, because it has no connected inputs or outputs.`,
	delayExplanation: (circuit: string) =>
		`The longest time a change at an input of “${circuit}” needs to reach an output, summed up over the components on the way.`,
	// Hierarchy
	defaultRoot: 'Circuit',
	hierarchy: 'Sub-circuit hierarchy',
	noSubCircuits: 'This circuit contains no sub-circuits.',
	hierarchyHint: 'Click a sub-circuit to look inside',
	collapse: 'Collapse',
	expand: 'Expand',
	show: (name: string) => `Show “${name}”`,
	openInSideView: 'Open in a side view',
	// Global tunnels
	globalTunnels: 'Global tunnels',
	noGlobalTunnels:
		'The project has no global tunnels. Tunnels marked as global connect to tunnels with the same name in all circuits.',
	filterTunnels: 'Filter tunnels',
	tunnels: 'Tunnels',
	noMatchingTunnels: 'No matching tunnels',
	circuitsUsing: 'Circuits using the tunnel',
	copied: (name: string) => `Copied “${name}”`,
	copyName: 'Copy name',
	singleCircuit: 'Used in a single circuit only, so it connects nothing.',
	openAndFind: (circuit: string) => `Open “${circuit}” and find the tunnel`,
	directionIn: 'In',
	directionOut: 'Out',
	directionInOut: 'In/Out',
	tunnelCount: (n: number) => `${count(n, 'tunnel', 'tunnels')} in the project and its libraries`,
} satisfies Catalog

export const t = translator('analysisDialogs', en)
