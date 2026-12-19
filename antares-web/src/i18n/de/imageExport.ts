import { formatNumber, type Translation } from '..'
import type { en } from '../en/imageExport'

export default {
	title: 'Bild exportieren',
	nothingToExport: 'Es gibt nichts zu exportieren. Füge zuerst Komponenten hinzu.',
	light: 'Hell',
	dark: 'Dunkel',
	darkTheme: (name) => `${name} (dunkel)`,
	symbolName: (circuit) => `${circuit} Symbol`,
	notCreated: 'Das Bild konnte nicht erstellt werden.',
	exported: (fileName) => `${fileName} exportiert`,
	preview: 'Vorschau des exportierten Bildes',
	format: 'Format',
	size: 'Grösse',
	pixels: (width, height) => `${formatNumber(width)} × ${formatNumber(height)} px`,
	vector: 'Vektorgrafik, frei skalierbar',
	colors: 'Farben',
	currentTheme: (theme) => `Aktuelles Design (${theme})`,
	transparent: 'Transparenter Hintergrund',
	fileName: 'Dateiname',
	tooLarge: 'Das Bild ist zu gross. Wähle eine kleinere Grösse.',
	cancel: 'Abbrechen',
	export: 'Exportieren',
} satisfies Translation<typeof en>
