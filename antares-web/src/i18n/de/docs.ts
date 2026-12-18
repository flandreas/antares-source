import type { Translation } from '..'
import type { en } from '../en/docs'

export default {
	showDocumentation: 'Dokumentation anzeigen',
	documentationOf: (name) => `Dokumentation von «${name}»`,
	noDocumentation: 'Diese Schaltung hat keine Dokumentation.',
	close: 'Schliessen',
	openCircuit: 'Öffne eine Schaltung, um ihre Dokumentation zu sehen.',
	mode: 'Dokumentationsmodus',
	write: 'Schreiben',
	preview: 'Vorschau',
	readOnly: 'Schreibgeschützt',
	openLarger: 'In grösserem Editor öffnen',
	placeholder:
		'Beschreibe, was diese Schaltung macht, ihre Ein- und Ausgänge…\n\nMarkdown wird unterstützt: # Überschrift, **fett**, *kursiv*, `Code`, - Listen, | Tabellen |.',
	markdownLabel: 'Dokumentation (Markdown)',
	noDocumentationYet: 'Noch keine Dokumentation',
	switchToWrite: 'Wechsle zu «Schreiben», um zu beschreiben, was diese Schaltung macht und welche Ein- und Ausgänge sie hat.',
	nothingToPreview: 'Noch nichts in der Vorschau.',
	savedHint: 'Markdown · Änderungen werden automatisch gespeichert',
	done: 'Fertig',
	tab: 'Doku',
	blockedImage: (host) => `Bild von ${host}, zum Laden klicken`,
	blockedImageAlt: (alt, host) => `${alt}: Bild von ${host}, zum Laden klicken`,
	loadImage: (host) => `Bild von ${host} laden`,
} satisfies Translation<typeof en>
