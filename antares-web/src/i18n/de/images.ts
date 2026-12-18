import { formatNumber, type Translation } from '..'
import type { en } from '../en/images'

export default {
	unsupported: 'Bildformat nicht unterstützt',
	chooseFormat: 'Wähle eine PNG-, JPEG-, GIF- oder SVG-Datei.',
	tooLarge: 'Bild zu gross',
	maxSize: (mb) => `Bilder können höchstens ${mb} MB gross sein.`,
	importTitle: 'Bild importieren',
	defaultName: 'Bild',
	import: 'Importieren',
	imported: (name) => `«${name}» importiert. Ziehe es aus dem Projekt-Panel auf eine Schaltung, um es dort anzuzeigen.`,
	exported: (fileName) => `${fileName} exportiert`,
	replace: 'Ersetzen…',
	download: 'Herunterladen',
	image: 'Bild',
	name: 'Name',
	rename: 'Umbenennen',
	format: 'Format',
	size: 'Grösse',
	fileSize: 'Dateigrösse',
	bytes: (n) => `${formatNumber(n)} Bytes`,
	kilobytes: (kb) => `${kb} KB`,
	usage:
		'Um dieses Bild in einer Schaltung anzuzeigen, ziehe es aus dem Projekt-Panel auf die Schaltung. Bildschalter können es als Bild für ein und aus verwenden.',
	importMenu: 'Bild importieren…',
} satisfies Translation<typeof en>
