import type { ItemKind } from '../../core/types'
import { formatNumber, translator, type Catalog } from '..'

const itemKinds: Record<ItemKind, string> = {
	circuit: 'circuit',
	truthTable: 'truth table',
	fsm: 'state machine',
	memory: 'memory',
	expression: 'expression',
	image: 'image',
}

export const en = {
	// Command palette
	menuNew: 'New',
	newKeywords: 'new create add',
	menuEdit: 'Edit',
	menuView: 'View',
	menuSimulation: 'Simulation',
	menuTools: 'Tools',
	menuHelp: 'Help',
	menuProject: 'Project',
	menuExport: 'Export',
	openItem: (kind: ItemKind) => `Open ${itemKinds[kind]}`,
	placeSubCircuit: 'Place sub-circuit',
	placeComponent: 'Place component',
	thisProject: 'This project',
	findCommand: 'Find command',
	paletteSearch: 'Type a command, a project item or a component to place…',
	noMatchingCommands: (query: string) => `Nothing matches “${query}”`,
	toChoose: 'to choose',
	toRun: 'to run',
	toClose: 'to close',
	results: (n: number) => (n === 1 ? '1 result' : `${formatNumber(n)} results`),
	commandPalette: 'Command palette',

	// Find bar
	find: 'Find…',
	findInCircuit: 'Find in circuit',
	contains: 'Contains',
	startsWith: 'Starts with',
	entireWord: 'Entire word',
	noMatches: 'No matches',
	matchOf: (current: number, count: number) => `${formatNumber(current)} of ${formatNumber(count)}`,
	matches: (n: number) => (n === 1 ? '1 match' : `${formatNumber(n)} matches`),
	matchCase: 'Match case',
	match: 'Match',
	howToMatch: 'How the text must match',
	previousMatch: 'Previous match (Shift+Enter)',
	nextMatch: 'Next match (Enter)',
	closeFind: (shortcut: string) => `Close (Esc) · reopen with ${shortcut}`,
} satisfies Catalog

export const t = translator('find', en)
