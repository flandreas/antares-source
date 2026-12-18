import type { Translation } from '..'
import type { en } from '../en/preferences'

export default {
	title: 'Einstellungen',
	done: 'Fertig',
	apply: 'Übernehmen und neu starten',
	restartNote: 'Der Editor startet neu, um Sprache und Darstellung zu übernehmen. Deine Arbeit ist gespeichert; Rückgängig beginnt von vorn.',

	general: 'Sprache und Erscheinungsbild',
	language: 'Sprache',
	systemDefault: (language) => `Systemstandard (${language})`,
	appearance: 'Erscheinungsbild',
	system: 'System',
	light: 'Hell',
	dark: 'Dunkel',
	systemHint: (dark) => `Folgt dem Erscheinungsbild Deines Systems (zurzeit ${dark ? 'dunkel' : 'hell'}).`,

	wires: 'Leitungen zeichnen',
	dragPins: 'Von Anschluss zu Anschluss ziehen',
	dragPinsHint: 'Leitungen werden automatisch verlegt.',
	dragPinsAlt: (alt) => ` Halte ${alt} gedrückt, um stattdessen Zwischenpunkte zu setzen.`,
	clickPins: 'Anschlüsse und Zwischenpunkte anklicken',
	clickPinsHint: 'Klicke auf einen Anschluss, klicke für jede Ecke und dann auf den Ziel-Anschluss.',
	clickPinsAlt: (alt) => ` Halte ${alt} gedrückt, um stattdessen zu ziehen.`,

	display: 'Darstellung von Schaltungen',
	displayUnavailable: 'Die Einstellungen zur Darstellung konnten nicht geladen werden.',

	setPointsConnect: 'Klicke auf einen Anschluss, klicke für jede Ecke und dann auf den Ziel-Anschluss.',
	setPointsBranchTouch: 'Um eine Leitung abzuzweigen, beende eine neue Leitung auf ihr.',
	setPointsBranch: (alt) => `Um eine Leitung abzuzweigen, beende eine neue Leitung auf ihr, oder ${alt}-klicke auf die Leitung, um dort eine zu beginnen.`,
	setPointsStatus: 'Anschluss und dann einen anderen Anschluss anklicken, um zu verbinden',
	setPointsConnectKeys: 'Anschluss anklicken, dann einen anderen',
	setPointsBranchKeys: (alt) => `${alt}-Klick auf eine Leitung`,
	autoLayoutConnect: 'Ziehe von einem Anschluss zu einem anderen, um sie zu verbinden.',
	autoLayoutBranchTouch: 'Um eine Leitung abzuzweigen, ziehe von einem ihrer Anschlüsse aus.',
	autoLayoutBranch: (alt) => `Um eine Leitung abzuzweigen, ziehe von einem ihrer Anschlüsse aus, oder halte ${alt} gedrückt und ziehe von der Leitung.`,
	autoLayoutStatus: 'von Anschluss zu Anschluss ziehen, um zu verbinden',
	autoLayoutConnectKeys: 'Von Anschluss zu Anschluss ziehen',
	autoLayoutBranchKeys: (alt) => `${alt} + von einer Leitung ziehen`,
} satisfies Translation<typeof en>
