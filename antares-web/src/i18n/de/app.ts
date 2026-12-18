import { formatNumber, type Translation } from '..'
import type { en } from '../en/app'

export default {
	openedElsewhere: 'Antares wurde in einem anderen Tab geöffnet',
	openElsewhere: 'Antares ist in einem anderen Tab geöffnet',
	oneTabOnly:
		'Es kann immer nur ein Tab Deine Projekte bearbeiten, damit sie sich nicht gegenseitig überschreiben. Dieser Tab macht weiter, sobald der andere geschlossen ist.',
	useHere: 'Hier verwenden',
	editorStopped: 'Der Editor wurde beendet',
	editorCouldNotStart: 'Der Editor konnte nicht gestartet werden',
	reload: 'Neu laden',
	noCircuitOpen: 'Keine Schaltung geöffnet',
	noCircuitHint: 'Wähle eine Schaltung im Projektbaum aus oder erstelle eine neue, um loszulegen.',
	newCircuit: 'Neue Schaltung',
	somethingWentWrong: 'Etwas ist schiefgegangen',
	dialogNotShown: 'Dieser Dialog konnte nicht angezeigt werden.',
	aboutTitle: 'Über Antares',
	aboutSummary: 'Ein Editor und Simulator für digitale und analoge Schaltungen, um zu lernen, wie Computer funktionieren.',
	aboutWeb:
		'Dieser Web-Editor verwendet denselben Kotlin-Kern wie Antares Desktop. Projekte werden in diesem Browser gespeichert; exportiere sie als .acp-Dateien, um sie in der Desktop-Anwendung zu öffnen.',
	documentation: 'Dokumentation',
	website: 'Website',
	reportIssue: 'Fehler melden',
	projectNotFound:
		'Das Projekt dieses Links ist nicht in diesem Browser. Projekte werden im Browser gespeichert, in dem sie erstellt wurden: Importiere die .acp-Datei des Projekts, um es hier zu öffnen.',
	libraryNotFound:
		'Die Bibliothek dieses Links ist nicht in diesem Browser. Bibliotheken werden im Browser gespeichert, in dem sie erstellt wurden: Importiere die .acl-Datei der Bibliothek, um sie hier zu öffnen.',
	itemNotFound: 'Diese Schaltung ist nicht mehr im Projekt.',
	projectGone: 'Dieses Projekt gibt es nicht mehr.',
	libraryGone: 'Diese Bibliothek gibt es nicht mehr.',

	editingDocument: (kind, name) => `${kind} «${name}» wird bearbeitet · Änderungen werden automatisch gespeichert`,
	simulationPaused: 'Simulation angehalten',
	simulating: 'Simulation läuft · Schalter und Taster anklicken · Teilschaltung doppelklicken, um hineinzuschauen',
	viewingSubCircuit: 'Teilschaltung wird angezeigt — Esc führt zurück',
	editingSymbol: 'Bearbeitung des Symbols, das diese Schaltung in anderen Schaltungen darstellt',
	itemsSelected: (n) => `${formatNumber(n)} Elemente ausgewählt`,
	wireSelected: 'Ziehen zum Umleiten · Entf zum Löschen',
	rotatableSelected: 'R zum Rotieren · Entf zum Löschen · Ziehen zum Verschieben',
	componentSelected: 'Entf zum Löschen · Ziehen zum Verschieben',
	idle: (wiring) => `Komponenten aus der Palette ziehen · ${wiring}`,
	toggleSidebar: 'Seitenleiste ein-/ausblenden',
	sidebar: 'Seitenleiste',
	cantSave: 'Änderungen können in diesem Browser gerade nicht gespeichert werden · neuer Versuch läuft',
	cantStore: 'Dieser Browser lässt Antares keine Projekte speichern · exportiere, um Deine Arbeit zu behalten',
	exportLibrary: 'Bibliothek exportieren',
	exportProject: 'Projekt exportieren',
	showIssues: 'Probleme anzeigen',
	issues: (n) => (n === 1 ? '1 Problem' : `${formatNumber(n)} Probleme`),
	toggleInspector: 'Eigenschaften ein-/ausblenden',
	inspector: 'Eigenschaften',
} satisfies Translation<typeof en>
