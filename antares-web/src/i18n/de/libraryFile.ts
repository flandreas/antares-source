import type { Translation } from '..'
import type { en } from '../en/libraryFile'

export default {
	damaged: 'Die Bibliotheksdatei ist beschädigt: Ihre library.xml kann nicht gelesen werden.',
	isProject: 'Die Datei ist ein Projekt. Importiere sie mit «Projektdatei importieren».',
	notLibrary: 'Die Datei ist keine Antares-Bibliotheksdatei.',
	importedLibrary: 'Importierte Bibliothek',
} satisfies Translation<typeof en>
