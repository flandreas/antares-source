import type { ItemKind } from '../../core/types'
import { formatNumber, type Translation } from '..'
import type { en } from '../en/find'

const itemKinds: Record<ItemKind, string> = {
	circuit: 'Schaltung',
	truthTable: 'Wahrheitstabelle',
	fsm: 'Zustandsautomat',
	memory: 'Speicherinhalt',
	expression: 'Ausdruck',
	image: 'Bild',
}

export default {
	menuNew: 'Neu',
	newKeywords: 'neu neue neuer neues erstellen anlegen new',
	menuEdit: 'Bearbeiten',
	menuView: 'Ansicht',
	menuSimulation: 'Simulation',
	menuTools: 'Werkzeuge',
	menuHelp: 'Hilfe',
	menuProject: 'Projekt',
	menuExport: 'Export',
	openItem: (kind) => `${itemKinds[kind]} öffnen`,
	placeSubCircuit: 'Teilschaltung platzieren',
	placeComponent: 'Komponente platzieren',
	thisProject: 'Dieses Projekt',
	findCommand: 'Befehl suchen',
	paletteSearch: 'Befehl, Projektelement oder zu platzierende Komponente eingeben…',
	noMatchingCommands: (query) => `Keine Treffer für «${query}»`,
	toChoose: 'auswählen',
	toRun: 'ausführen',
	toClose: 'schliessen',
	results: (n) => (n === 1 ? '1 Ergebnis' : `${formatNumber(n)} Ergebnisse`),
	commandPalette: 'Befehlspalette',

	find: 'Suchen…',
	findInCircuit: 'In Schaltung suchen',
	contains: 'Enthält',
	startsWith: 'Beginnt mit',
	entireWord: 'Ganzes Wort',
	noMatches: 'Keine Treffer',
	matchOf: (current, count) => `${formatNumber(current)} von ${formatNumber(count)}`,
	matches: (n) => `${formatNumber(n)} Treffer`,
	matchCase: 'Gross-/Kleinschreibung beachten',
	match: 'Übereinstimmung',
	howToMatch: 'Wie der Text übereinstimmen muss',
	previousMatch: 'Vorheriger Treffer (Shift+Enter)',
	nextMatch: 'Nächster Treffer (Enter)',
	closeFind: (shortcut) => `Schliessen (Esc) · wieder öffnen mit ${shortcut}`,
} satisfies Translation<typeof en>
