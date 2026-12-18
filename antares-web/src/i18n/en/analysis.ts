import { translator, type Catalog } from '..'

export const en = {
	issues: 'Issues',
	probeLog: 'Probe log',
	findUnconnected: 'Find unconnected ports…',
	statistics: 'Circuit statistics',
	propagationDelay: 'Propagation delay',
	hierarchy: 'Sub-circuit hierarchy',
	globalTunnels: 'Global tunnels',
	clearIssues: 'Clear the issues found while simulating',
	clearLog: 'Clear log',
	close: 'Close (Esc)',
	noIssues:
		'No issues. Unconnected inputs and design errors such as mismatched bit widths show up here while you edit, together with problems found while simulating.',
	showIssue: 'Show where the issue occurs',
	error: 'Error',
	warning: 'Warning',
	noLog: 'Probes with logging enabled record their values here while the simulation runs.',
	time: 'Time',
	logTruncated: 'Older entries are not shown',
} satisfies Catalog

export const t = translator('analysis', en)
