import { formatNumber, type Translation } from '..'
import type { en } from '../en/fsmEditor'

const count = (n: number, one: string, other: string) => (n === 1 ? `1 ${one}` : `${formatNumber(n)} ${other}`)

export default {
	editor: 'Editor für Zustandsautomaten',
	toolSelect: 'Auswählen und verschieben',
	toolState: 'Zustand hinzufügen: auf die Fläche klicken',
	toolTransition: 'Übergang hinzufügen: von einem Zustand zum anderen ziehen',
	toolWithKey: (label, key) => `${label} (${key})`,
	tools: 'Werkzeuge für Zustandsautomaten',
	toolLock: 'Werkzeug nach Gebrauch behalten, um mehrere Zustände oder Übergänge nacheinander hinzuzufügen',
	createTruthTableTitle: 'Eine Wahrheitstabelle erzeugen, die diesen Zustandsautomaten implementiert',
	createTruthTable: 'Wahrheitstabelle erzeugen',
	createCircuitTitle: 'Eine Schaltung erzeugen, die diesen Zustandsautomaten implementiert',
	createCircuit: 'Schaltung erzeugen…',
	emptyTitle: 'Leerer Zustandsautomat',
	emptyEditable:
		'Wähle das Zustands-Werkzeug (S) und klicke auf die Fläche, um Zustände hinzuzufügen. Ziehe dann mit dem Übergangs-Werkzeug (T) von Zustand zu Zustand.',
	emptyReadOnly: 'Dieser Zustandsautomat hat keine Zustände.',
	emptyHint: 'Wähle einen Zustand oder Übergang aus, um seinen Namen, seine Bedingungen und Ausgaben im Inspektor zu bearbeiten.',
	zoomOut: 'Verkleinern',
	zoomReset: 'Auf 100% zurücksetzen',
	zoomIn: 'Vergrössern',
	zoomFit: 'Anpassen',
	groupGeneral: 'Eigenschaften',
	groupDocumentation: 'Dokumentation',
	groupAppearance: 'Darstellung',
	selection: 'Auswahl',
	state: (n) => `Zustand ${n}`,
	noCommonProperties: 'Keine gemeinsamen Eigenschaften.',
	summary: (states, transitions) =>
		`${count(states, 'Zustand', 'Zustände')} · ${count(transitions, 'Übergang', 'Übergänge')}`,
	initialStateHint: 'Genau ein Zustand muss der Anfangszustand sein, mit der Zustandsnummer 0.',
	bendHint: 'Ziehe die Mitte eines Übergangs, um ihn zu biegen.',
	syntax: 'Syntax',
	conditionHint:
		'Bedingungen prüfen Eingänge: «E» (E ist 1), «E=0», kombiniert mit & und |, z.B. «E & R=0». Ohne Namen prüfen «0» oder «1» den Eingang I.',
	outputHint: 'Ausgaben stehen bei Zuständen (Moore) oder Übergängen (Mealy), z.B. «1» oder «A=1, B=0x2».',
	wholeNumber: 'Bitte gib eine ganze Zahl von mindestens 0 ein.',
	validNumber: 'Bitte gib eine gültige Zahl ein.',
} satisfies Translation<typeof en>
