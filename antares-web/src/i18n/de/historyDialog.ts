import type { Translation } from '..'
import type { en } from '../en/historyDialog'

export default {
	today: (time) => `Heute, ${time}`,
	beforeRestoring: 'Vor dem Wiederherstellen',
	couldNotRestore: 'Diese Version konnte nicht wiederhergestellt werden.',
	theCircuit: 'die Schaltung',
	restored: (name) => `«${name}» wiederhergestellt`,
	restoredAsOf: (name, when) => `«${name}» wiederhergestellt (Stand: ${when})`,
	deletedCircuits: 'Gelöschte Schaltungen',
	historyOf: (name) => `Versionsverlauf von «${name}»`,
	noDeleted: 'In diesem Browser sind keine gelöschten Schaltungen dieses Projekts gespeichert.',
	noVersions:
		'Noch keine früheren Versionen. Während Du bearbeitest, wird alle paar Minuten und beim Schliessen der Schaltung eine Version behalten, und vor Änderungen wie dem Entfernen vieler Bauteile, dem Extrahieren einer Teilschaltung oder dem Übernehmen von KI-Vorschlägen.',
	unnamed: 'Unbenannte Schaltung',
	deleted: (when) => `Gelöscht ${when}`,
	versions: 'Versionen',
	reasonAutosave: 'Automatisch gespeichert',
	reasonBeforeRemoval: 'Vor dem Entfernen von Bauteilen',
	reasonOnLeaving: 'Letzter Stand beim Schliessen',
	reasonDeleted: 'Vor dem Löschen',
	noPreview: 'Keine Vorschau',
	emptyCircuit: 'Leere Schaltung',
	previewAlt: 'Vorschau der ausgewählten Version',
	restoreAddsNote: 'Beim Wiederherstellen wird die Schaltung wieder zum Projekt hinzugefügt.',
	restoreReplacesNote: (shortcut) => `Beim Wiederherstellen wird die Schaltung ersetzt; «Rückgängig» (${shortcut}) holt sie zurück.`,
	close: 'Schliessen',
	cancel: 'Abbrechen',
	restoreCircuit: 'Schaltung wiederherstellen',
	restoreVersion: 'Diese Version wiederherstellen',
} satisfies Translation<typeof en>
