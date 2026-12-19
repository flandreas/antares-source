import type { Translation } from '..'
import type { en } from '../en/toolDialogs'

export default {
	symbolTitle: (name) => `Symbol von «${name}»`,
	symbolEditor: 'Symboleditor',
	undo: (shortcut) => `Rückgängig (${shortcut})`,
	redo: (shortcut) => `Wiederholen (${shortcut})`,
	symbolHint: 'Änderungen gelten nur für diese Verwendung der Teilschaltung.',
	cancel: 'Abbrechen',
	apply: 'Übernehmen',
	close: 'Schliessen',
	renameTitle: 'Ein- und Ausgänge umbenennen',
	zoomToPort: 'Zum ausgewählten Anschluss zoomen',
	noPorts: 'Diese Schaltung hat keine Ein- oder Ausgänge.',
	name: 'Name',
	type: 'Typ',
	nameOf: (port) => `Name von ${port}`,
	embedTitle: 'In Webseite einbetten',
	theme: 'Design',
	embedNote:
		'Das HTML zeigt diese Schaltung im Online-Viewer. Es funktioniert nur für online veröffentlichte Projekte, nicht für Projekte, die nur in diesem Browser gespeichert sind.',
	copy: 'Kopieren',
	copied: 'Code zum Einbetten kopiert',
} satisfies Translation<typeof en>
