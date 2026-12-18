import { formatNumber, type Translation } from '..'
import type { en } from '../en/projectFile'

const file = (kind: 'project' | 'library') => (kind === 'library' ? 'Bibliotheksdatei' : 'Projektdatei')

export default {
	tooLarge: (kind, mb) => `Die ${file(kind)} ist zu gross (mehr als ${formatNumber(mb)} MB).`,
	tooLargeUnpacked: (kind, mb, files) =>
		`Die ${file(kind)} ist entpackt zu gross (mehr als ${formatNumber(mb)} MB oder ${formatNumber(files)} Dateien).`,
	notAntaresFile: (kind) => `Die Datei ist keine Antares-${file(kind)} oder sie ist beschädigt.`,
	noLibraryXml: (kind) => `Die Datei ist keine Antares-${file(kind)}: Sie enthält keine library.xml.`,
	several: (kind, n) =>
		`Die Datei enthält ${formatNumber(n)} ${kind === 'library' ? 'Bibliotheken' : 'Projekte'}; importiere sie einzeln.`,
	damaged: 'Die Projektdatei ist beschädigt: Ihre library.xml kann nicht gelesen werden.',
	isLibrary: 'Die Datei ist eine Bibliothek. Importiere sie unter «Deine Bibliotheken».',
	notProject: 'Die Datei ist keine Antares-Projektdatei.',
	importedProject: 'Importiertes Projekt',
} satisfies Translation<typeof en>
